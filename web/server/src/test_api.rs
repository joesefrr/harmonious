//! What the W0 test pages ask for: albums, songs, covers and sound.

use std::sync::Arc;

use axum::{
    Json, Router,
    extract::{Path, Query, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    routing::get,
};
use serde::{Deserialize, Serialize};

use crate::{jellyfin::Jellyfin, range, tones};

#[derive(Serialize)]
pub struct Album {
    pub id: String,
    pub name: String,
    pub by: String,
    pub cover: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Track {
    pub title: String,
    pub seconds: f64,
    pub url: String,
    pub track_gain: Option<f32>,
    pub album_gain: Option<f32>,
}

#[derive(Serialize)]
struct Albums {
    /// Whether a Jellyfin server is set up, even if it didn't answer.
    connected: bool,
    problem: Option<String>,
    albums: Vec<Album>,
}

#[derive(Deserialize)]
struct Search {
    #[serde(default)]
    search: String,
}

type Server = State<Arc<Option<Jellyfin>>>;

pub fn routes(jellyfin: Option<Jellyfin>) -> Router {
    Router::new()
        .route("/albums", get(albums))
        .route("/albums/{id}", get(tracks))
        .route("/cover/{id}", get(cover))
        .route("/audio/{id}", get(audio))
        .route("/tone/{album}/{song}", get(tone))
        .with_state(Arc::new(jellyfin))
}

async fn albums(State(jellyfin): Server, Query(query): Query<Search>) -> Json<Albums> {
    let mut found = Albums { connected: jellyfin.is_some(), problem: None, albums: Vec::new() };
    if let Some(server) = jellyfin.as_ref() {
        match server.albums(query.search.trim()).await {
            Ok(albums) => found.albums = albums,
            Err(problem) => {
                eprintln!("{problem}");
                found.problem = Some(problem);
            }
        }
    }
    found.albums.extend(tones::albums());
    Json(found)
}

async fn tracks(State(jellyfin): Server, Path(id): Path<String>) -> Response {
    if let Some(tracks) = tones::tracks(&id) {
        return Json(tracks).into_response();
    }
    match jellyfin.as_ref() {
        Some(server) if is_item_id(&id) => match server.tracks(&id).await {
            Ok(tracks) => Json(tracks).into_response(),
            Err(problem) => (StatusCode::BAD_GATEWAY, problem).into_response(),
        },
        _ => StatusCode::NOT_FOUND.into_response(),
    }
}

async fn cover(State(jellyfin): Server, Path(id): Path<String>, headers: HeaderMap) -> Response {
    match jellyfin.as_ref() {
        Some(server) if is_item_id(&id) => server.cover(&id, &headers).await,
        _ => StatusCode::NOT_FOUND.into_response(),
    }
}

async fn audio(State(jellyfin): Server, Path(id): Path<String>, headers: HeaderMap) -> Response {
    match jellyfin.as_ref() {
        Some(server) if is_item_id(&id) => server.audio(&id, &headers).await,
        _ => StatusCode::NOT_FOUND.into_response(),
    }
}

async fn tone(Path((album, song)): Path<(String, usize)>, headers: HeaderMap) -> Response {
    match tones::wav(&album, song) {
        Some(file) => range::respond(&headers, "audio/wav", file),
        None => StatusCode::NOT_FOUND.into_response(),
    }
}

/// Jellyfin's IDs are 32 hexadecimal digits. Nothing else gets into an address we ask for, so the
/// proxy can't be used to fetch other things.
fn is_item_id(id: &str) -> bool {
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
