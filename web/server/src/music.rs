//! What the player asks for: songs, covers and sound, and where it says what it is playing.

use std::sync::Arc;

use axum::{
    Json, Router,
    extract::{Path, Query, State},
    http::{HeaderMap, HeaderValue, StatusCode, header},
    response::Response,
    routing::{get, post},
};
use serde::{Deserialize, Serialize};

use crate::{app::App, problem::Problem, store::Session, visitor::Visitor};

#[derive(Serialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
pub struct Song {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_id: Option<String>,
    /// Takes a `width` as well, in pixels.
    pub cover: Option<String>,
    pub seconds: f64,
    /// Whether this browser can play the file as it is.
    pub direct: bool,
    /// How much data it takes as it is, in kilobits a second.
    pub kbps: Option<u32>,
    pub track_gain: Option<f32>,
    pub album_gain: Option<f32>,
}

#[derive(Clone, Copy, Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "lowercase")]
pub enum Moment {
    Start,
    Progress,
    Stop,
}

/// Where a song has got to, for Jellyfin's play counts and "now playing".
#[derive(Deserialize)]
#[cfg_attr(test, derive(ts_rs::TS), ts(export, export_to = "../../ui/src/lib/types.ts"))]
#[serde(rename_all = "camelCase")]
pub struct Report {
    pub moment: Moment,
    pub song_id: String,
    pub seconds: f64,
    pub paused: bool,
    pub converted: bool,
}

#[derive(Deserialize)]
struct Playable {
    /// See `formats`.
    #[serde(default)]
    can: String,
}

#[derive(Deserialize)]
struct Size {
    width: Option<u32>,
}

#[derive(Deserialize)]
struct Conversion {
    /// Where in the song to begin, in seconds.
    #[serde(default)]
    from: f64,
    /// For exact gapless, as MP3 adds a little silence at both ends.
    #[serde(default)]
    lossless: bool,
    /// The quality, in kilobits a second. Lossless sound has no use for it.
    kbps: Option<u32>,
}

type Shared = State<Arc<App>>;

pub fn routes() -> Router<Arc<App>> {
    Router::new()
        .route("/albums/{id}/songs", get(album_songs))
        .route("/covers/{id}", get(cover))
        .route("/songs/{id}/file", get(file))
        .route("/songs/{id}/converted", get(converted))
        .route("/playing", post(playing))
}

async fn album_songs(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    Query(query): Query<Playable>,
) -> Result<Json<Vec<Song>>, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    app.jellyfin.songs(&session, &id, &query.can).await.map(Json)
}

async fn cover(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    Query(size): Query<Size>,
    headers: HeaderMap,
) -> Result<Response, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    let width = size.width.unwrap_or(480).clamp(32, 1280);
    let mut response = app.jellyfin.cover(&session, &id, width, &headers).await;
    if response.status().is_success() {
        // The address changes with the picture, so the browser can keep it.
        let keep = HeaderValue::from_static("private, max-age=2592000");
        response.headers_mut().insert(header::CACHE_CONTROL, keep);
    }
    Ok(response)
}

async fn file(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    headers: HeaderMap,
) -> Result<Response, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    Ok(app.jellyfin.audio(&session, &id, &headers).await)
}

async fn converted(
    State(app): Shared,
    visitor: Visitor,
    Path(id): Path<String>,
    Query(asked): Query<Conversion>,
) -> Result<Response, Problem> {
    let session = allowed(&app, &visitor, &id)?;
    let kbps = asked.kbps.unwrap_or(320).clamp(64, 320);
    Ok(app.jellyfin.converted(&session, &id, asked.from, asked.lossless, kbps).await)
}

async fn playing(
    State(app): Shared,
    visitor: Visitor,
    Json(report): Json<Report>,
) -> Result<StatusCode, Problem> {
    let session = allowed(&app, &visitor, &report.song_id)?;
    app.jellyfin.report(&session, &report).await?;
    Ok(StatusCode::NO_CONTENT)
}

/// The session of whoever asks for the item `id`.
pub fn allowed(app: &App, visitor: &Visitor, id: &str) -> Result<Session, Problem> {
    if !is_item_id(id) {
        return Err(Problem::new(StatusCode::NOT_FOUND, "There is no such item."));
    }
    signed_in(app, visitor)
}

pub fn signed_in(app: &App, visitor: &Visitor) -> Result<Session, Problem> {
    app.session(visitor)?.ok_or_else(|| Problem::new(StatusCode::UNAUTHORIZED, "You are signed out."))
}

/// Jellyfin's IDs are 32 hexadecimal digits. Nothing else gets into an address we ask for, so the
/// proxy can't be used to fetch other things.
pub fn is_item_id(id: &str) -> bool {
    id.len() == 32 && id.bytes().all(|b| b.is_ascii_hexdigit())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_item_ids_are_passed_on() {
        assert!(is_item_id("0123456789abcdef0123456789ABCDEF"));
        assert!(!is_item_id("0123456789abcdef0123456789abcde"));
        assert!(!is_item_id("../../System/Info?aaaaaaaaaaaaaa"));
        assert!(!is_item_id(""));
    }
}
