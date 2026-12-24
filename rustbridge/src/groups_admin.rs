//! Creating a group and changing who is in one.
//!
//! Every function here runs only because a person tapped something: one request per tap, and
//! WhatsApp's own answer for each participant is handed back to the app instead of being
//! flattened into a single yes/no. That matters because the two answers people actually need to
//! see are "you are not an admin here" and "that person is already in the group", and a generic
//! failure hides both.
//!
//! Errors carry a stable tag before the first colon (`forbidden`, `not_member`, `offline`,
//! `rate_limited`, `invalid`, `conflict`, `failed`) so the Kotlin side can pick the sentence to
//! show without reading English prose.

use serde_json::{json, Value};
use whatsapp_rust::features::{
    GroupCreateOptions, GroupDescription, GroupError, GroupParticipantOptions, GroupSubject,
    ParticipantChangeResponse, PreviousDescription,
};
use whatsapp_rust::wacore_binary::{Jid, JidExt};
use whatsapp_rust::IqError;

use crate::jid_helpers::{canonical_jid_str, parse_jid_flexible, split_csv};
use crate::runtime::{looks_like_rate_limit_error, BridgeRuntime};

/// WhatsApp's ceiling on how many people one group holds. Checked before the request so a typo
/// cannot produce a 50-person add that the server would refuse halfway through.
pub const MAX_GROUP_PARTICIPANTS: usize = 1024;

/// Turns an engine error into `tag: sentence`.
fn group_error(op: &str, err: &GroupError) -> String {
    let text = err.to_string();
    if looks_like_rate_limit_error(&text) {
        return format!("rate_limited: {op} is being held back by WhatsApp for a moment");
    }
    match err {
        GroupError::Iq(IqError::ServerError { code, .. }) => match *code {
            403 => format!("forbidden: {op} refused, only a group admin can do that"),
            401 => format!("not_member: {op} refused, you are not in this group"),
            404 => format!("not_found: {op} refused, that group no longer exists"),
            other => format!("server: {op} refused by WhatsApp ({other})"),
        },
        GroupError::Iq(IqError::NotConnected) => format!("offline: {op} needs a connection"),
        GroupError::InvalidRequest(reason) => format!("invalid: {reason}"),
        GroupError::DescriptionConflict => {
            format!("conflict: the group description changed, so {op} needs another try")
        }
        _ => format!("failed: {op} failed: {text}"),
    }
}

/// Trips the shared rate-limit breaker when WhatsApp said "too much", so the rest of the app
/// stops asking for a minute instead of making it worse.
fn note_failure(runtime: &BridgeRuntime, message: &str) {
    if looks_like_rate_limit_error(message) {
        runtime.trip_rate_limit(60);
    }
}

/// The tag WhatsApp puts on a participant it refused, in words the app can show.
fn participant_reason(code: &str) -> &'static str {
    match code {
        "200" => "ok",
        "403" => "forbidden",
        "406" => "not_acceptable",
        "408" => "not_member",
        "409" => "conflict",
        "500" => "server",
        _ => "refused",
    }
}

/// One row per participant, whether the change landed or not.
fn participant_results(results: &[ParticipantChangeResponse]) -> Value {
    let rows: Vec<Value> = results
        .iter()
        .map(|r| {
            let status = r.status.clone().unwrap_or_default();
            let error = r.error.clone().unwrap_or_default();
            let code = if error.is_empty() { status.as_str() } else { error.as_str() };
            json!({
                "jid": canonical_jid_str(&r.jid.to_string()),
                "phoneJid": r
                    .phone_number
                    .as_ref()
                    .map(|j| canonical_jid_str(&j.to_string()))
                    .unwrap_or_default(),
                "ok": r.is_ok(),
                "status": status,
                "error": error,
                "reason": participant_reason(code),
            })
        })
        .collect();
    json!({ "results": rows })
}

/// Parses the app's comma separated participant list, dropping repeats and refusing anything
/// that is not a person (a group or channel JID here would be a bug in the caller, and sending
/// it to WhatsApp would fail the whole request).
fn parse_participants(csv: &str) -> Result<Vec<Jid>, String> {
    let mut out: Vec<Jid> = Vec::new();
    for raw in split_csv(csv) {
        let jid = parse_jid_flexible(&raw)?;
        if jid.is_group() || jid.is_newsletter() || jid.is_status_broadcast() {
            return Err(format!("invalid: {raw} is not a person"));
        }
        if !out.contains(&jid) {
            out.push(jid);
        }
    }
    if out.is_empty() {
        return Err("invalid: pick at least one person".to_string());
    }
    if out.len() > MAX_GROUP_PARTICIPANTS {
        return Err(format!(
            "invalid: a group holds {MAX_GROUP_PARTICIPANTS} people at most"
        ));
    }
    Ok(out)
}

/// Creates a group with `subject` and these participants, and returns it.
///
/// The app opens the new chat from the returned `jid`; a `GROUPS_SYNC_BATCH` event goes out too
/// so the chat list shows it even if that screen was not the one that asked.
pub async fn create_group_json(
    runtime: &BridgeRuntime,
    subject: &str,
    participants_csv: &str,
) -> Result<String, String> {
    let client = runtime
        .client_arc()
        .ok_or_else(|| "offline: not connected".to_string())?;
    let subject = subject.trim();
    if subject.is_empty() {
        return Err("invalid: a group needs a subject".to_string());
    }
    let subject = GroupSubject::new(subject).map_err(|e| format!("invalid: {e}"))?;
    let participants = parse_participants(participants_csv)?;

    let options = GroupCreateOptions::new(subject.into_string()).with_participants(
        participants
            .iter()
            .cloned()
            .map(GroupParticipantOptions::new)
            .collect(),
    );
    let result = client.groups().create_group(options).await.map_err(|e| {
        let message = group_error("create group", &e);
        note_failure(runtime, &message);
        message
    })?;

    let meta = result.metadata;
    let jid = canonical_jid_str(&meta.id.to_string());
    let name = meta.subject.clone().unwrap_or_default();
    let count = meta.participant_count.unwrap_or(meta.participants.len() as u32);
    let members: Vec<String> = meta
        .participants
        .iter()
        .map(|p| canonical_jid_str(&p.jid.to_string()))
        .collect();

    runtime.emit_json(
        "GROUPS_SYNC_BATCH",
        json!({
            "groups": [{
                "jid": jid.clone(),
                "name": name.clone(),
                "topic": "",
                "isCommunityParent": meta.is_parent_group,
                "parentGroupJid": "",
                "isDefaultSubgroup": false,
            }],
        }),
    );

    Ok(json!({
        "jid": jid,
        "subject": name,
        "participantCount": count,
        "participants": members,
    })
    .to_string())
}

async fn change_participants(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    participants_csv: &str,
    op: &str,
) -> Result<String, String> {
    let client = runtime
        .client_arc()
        .ok_or_else(|| "offline: not connected".to_string())?;
    let gjid = parse_jid_flexible(group_jid_str)?;
    if !gjid.is_group() {
        return Err("invalid: that is not a group".to_string());
    }
    let participants = parse_participants(participants_csv)?;
    let groups = client.groups();
    let results = match op {
        "add" => groups.add_participants(&gjid, &participants).await,
        "remove" => groups.remove_participants(&gjid, &participants).await,
        "promote" => groups.promote_participants(&gjid, &participants).await,
        "demote" => groups.demote_participants(&gjid, &participants).await,
        other => return Err(format!("invalid: unknown group change '{other}'")),
    }
    .map_err(|e| {
        let message = group_error(op, &e);
        note_failure(runtime, &message);
        message
    })?;

    Ok(participant_results(&results).to_string())
}

/// Adds people to a group. `{"results": [...]}` says who went in and who was refused.
pub async fn add_participants_json(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    participants_csv: &str,
) -> Result<String, String> {
    change_participants(runtime, group_jid_str, participants_csv, "add").await
}

/// Removes people from a group.
pub async fn remove_participants_json(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    participants_csv: &str,
) -> Result<String, String> {
    change_participants(runtime, group_jid_str, participants_csv, "remove").await
}

/// Makes people admins.
pub async fn promote_participants_json(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    participants_csv: &str,
) -> Result<String, String> {
    change_participants(runtime, group_jid_str, participants_csv, "promote").await
}

/// Takes admin rights away.
pub async fn demote_participants_json(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    participants_csv: &str,
) -> Result<String, String> {
    change_participants(runtime, group_jid_str, participants_csv, "demote").await
}

/// Leaves the group. The app deletes the chat row itself once this succeeds.
pub async fn leave_group(runtime: &BridgeRuntime, group_jid_str: &str) -> Result<(), String> {
    let client = runtime
        .client_arc()
        .ok_or_else(|| "offline: not connected".to_string())?;
    let gjid = parse_jid_flexible(group_jid_str)?;
    if !gjid.is_group() {
        return Err("invalid: that is not a group".to_string());
    }
    client.groups().leave(&gjid).await.map_err(|e| {
        let message = group_error("leave group", &e);
        note_failure(runtime, &message);
        message
    })
}

/// Renames the group. Returns the subject the server accepted, trimmed the way it stores it.
pub async fn set_subject_json(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    subject: &str,
) -> Result<String, String> {
    let client = runtime
        .client_arc()
        .ok_or_else(|| "offline: not connected".to_string())?;
    let gjid = parse_jid_flexible(group_jid_str)?;
    if !gjid.is_group() {
        return Err("invalid: that is not a group".to_string());
    }
    let subject = subject.trim();
    if subject.is_empty() {
        return Err("invalid: a group needs a subject".to_string());
    }
    let subject = GroupSubject::new(subject).map_err(|e| format!("invalid: {e}"))?;
    let accepted = subject.as_str().to_string();
    client
        .groups()
        .set_subject(&gjid, subject)
        .await
        .map_err(|e| {
            let message = group_error("change subject", &e);
            note_failure(runtime, &message);
            message
        })?;
    runtime.emit_json(
        "CHAT_META_UPDATE",
        json!({
            "kind": "GROUP_NAME",
            "jid": canonical_jid_str(&gjid.to_string()),
            "altJid": "",
            "name": accepted,
            "timestamp": crate::runtime::now_millis(),
        }),
    );
    Ok(json!({ "subject": accepted }).to_string())
}

/// Sets the group description. An empty string deletes it, which is what WhatsApp does with an
/// empty description rather than storing a blank one.
pub async fn set_description_json(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    description: &str,
) -> Result<String, String> {
    let client = runtime
        .client_arc()
        .ok_or_else(|| "offline: not connected".to_string())?;
    let gjid = parse_jid_flexible(group_jid_str)?;
    if !gjid.is_group() {
        return Err("invalid: that is not a group".to_string());
    }
    let trimmed = description.trim();
    let value = if trimmed.is_empty() {
        None
    } else {
        Some(GroupDescription::new(trimmed).map_err(|e| format!("invalid: {e}"))?)
    };
    client
        .groups()
        .set_description(&gjid, value, PreviousDescription::Resolve)
        .await
        .map_err(|e| {
            let message = group_error("change description", &e);
            note_failure(runtime, &message);
            message
        })?;
    Ok(json!({ "description": trimmed }).to_string())
}

/// Reads the group's invite link, or makes a new one when `reset` is true. A reset invalidates
/// the old link, so the app asks first and this runs only after the person said yes.
pub async fn invite_link_json(
    runtime: &BridgeRuntime,
    group_jid_str: &str,
    reset: bool,
) -> Result<String, String> {
    let client = runtime
        .client_arc()
        .ok_or_else(|| "offline: not connected".to_string())?;
    let gjid = parse_jid_flexible(group_jid_str)?;
    if !gjid.is_group() {
        return Err("invalid: that is not a group".to_string());
    }
    let link = client.groups().get_invite_link(&gjid, reset).await.map_err(|e| {
        let message = group_error(if reset { "reset invite link" } else { "read invite link" }, &e);
        note_failure(runtime, &message);
        message
    })?;
    Ok(json!({ "link": link, "reset": reset }).to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn refusal_tags_match_what_the_app_shows() {
        assert_eq!(participant_reason("200"), "ok");
        assert_eq!(participant_reason("403"), "forbidden");
        assert_eq!(participant_reason("409"), "conflict");
        assert_eq!(participant_reason(""), "refused");
    }

    #[test]
    fn a_group_or_channel_is_not_a_person_to_add() {
        assert!(parse_participants("120363000000000000@g.us").is_err());
        assert!(parse_participants("120363000000000000@newsletter").is_err());
        assert!(parse_participants("").is_err());
        assert_eq!(parse_participants("201035186011").unwrap().len(), 1);
        // A repeat is one person, not two.
        assert_eq!(
            parse_participants("201035186011,201035186011@s.whatsapp.net")
                .unwrap()
                .len(),
            1
        );
    }
}
