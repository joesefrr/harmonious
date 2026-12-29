//! The little of Jellyfin's API that the test pages need.
//!
//! It uses an API key, as there is no sign-in yet. The key stays here; the browser never sees it.

use std::time::Duration;

use axum::{
    body::Body,
    http::{HeaderMap, StatusCode, header},
    response::{IntoResponse, Response},
};
use reqwest::{Client, RequestBuilder};
use serde::{Deserialize, de::DeserializeOwned};

use crate::test_api::{Album, Track};

/// Jellyfin counts time in ticks of 100 nanoseconds.
const TICKS_PER_SECOND: f64 = 10_000_000.0;

pub struct Jellyfin {
    url: String,
    authorization: String,
    client: Client,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Items {
    items: Vec<Item>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct Item {
    id: String,
    name: Option<String>,
    album_artist: Option<String>,
    run_time_ticks: Option<i64>,
    normalization_gain: Option<f32>,
    album_normalization_gain: Option<f32>,
    #[serde(default)]
    image_tags: ImageTags,
}

#[derive(Default, Deserialize)]
#[serde(rename_all = "PascalCase")]
struct ImageTags {
    primary: Option<String>,
}

impl Jellyfin {
    /// None if neither setting is given.
    pub fn from_settings(url: Option<String>, key: Option<String>) -> Result<Option<Self>, String> {
        let (url, key) = match (url, key) {
            (None, None) => return Ok(None),
            (Some(url), Some(key)) => (url, key),
            (Some(_), None) => return Err("JELLYFIN_URL is set, but JELLYFIN_API_KEY isn't.".into()),
            (None, Some(_)) => return Err("JELLYFIN_API_KEY is set, but JELLYFIN_URL isn't.".into()),
        };
        if !url.starts_with("http://") && !url.starts_with("https://") {
            return Err(format!("JELLYFIN_URL should start with http:// or https://, not \"{url}\"."));
        }
        if !key.bytes().all(|b| b.is_ascii_alphanumeric()) {
            return Err("JELLYFIN_API_KEY should be only letters and digits.".into());
        }
        let client =
            Client::builder().connect_timeout(Duration::from_secs(8)).build().map_err(|e| e.to_string())?;
        Ok(Some(Self {
            url: url.trim_end_matches('/').to_owned(),
            authorization: format!(
                "MediaBrowser Client=\"Harmonious Web\", Device=\"Server\", DeviceId=\"harmonious-web-test\", \
                 Version=\"{}\", Token=\"{key}\"",
                env!("CARGO_PKG_VERSION"),
            ),
            client,
        }))
    }

    pub fn url(&self) -> &str {
        &self.url
    }

    /// Up to 24 albums: a random choice, or those matching `search`.
    pub async fn albums(&self, search: &str) -> Result<Vec<Album>, String> {
        let mut query = vec![("includeItemTypes", "MusicAlbum"), ("recursive", "true"), ("limit", "24")];
        if search.is_empty() {
            query.push(("sortBy", "Random"));
        } else {
            query.push(("searchTerm", search));
        }
        let found: Items = self.json(self.get("/Items").query(&query)).await?;
        Ok(found
            .items
            .into_iter()
            .map(|item| Album {
                cover: item.image_tags.primary.map(|_| format!("/api/test/cover/{}", item.id)),
                id: item.id,
                name: item.name.unwrap_or_default(),
                by: item.album_artist.unwrap_or_default(),
            })
            .collect())
    }

    /// The songs of an album, in the same order as the TV app.
    pub async fn tracks(&self, album: &str) -> Result<Vec<Track>, String> {
        let found: Items = self
            .json(self.get("/Items").query(&[
                ("parentId", album),
                ("includeItemTypes", "Audio"),
                ("recursive", "true"),
                ("sortBy", "ParentIndexNumber,IndexNumber,SortName"),
            ]))
            .await?;
        Ok(found
            .items
            .into_iter()
            .map(|item| Track {
                title: item.name.unwrap_or_default(),
                seconds: item.run_time_ticks.unwrap_or(0) as f64 / TICKS_PER_SECOND,
                url: format!("/api/test/audio/{}", item.id),
                track_gain: item.normalization_gain,
                album_gain: item.album_normalization_gain,
            })
            .collect())
    }

    pub async fn cover(&self, id: &str, headers: &HeaderMap) -> Response {
        let path = format!("/Items/{id}/Images/Primary");
        self.pass_on(self.get(&path).query(&[("maxWidth", "480")]), headers).await
    }

    /// The song's own file, unconverted.
    pub async fn audio(&self, id: &str, headers: &HeaderMap) -> Response {
        let path = format!("/Audio/{id}/stream");
        self.pass_on(self.get(&path).query(&[("static", "true")]), headers).await
    }

    fn get(&self, path: &str) -> RequestBuilder {
        self.client.get(format!("{}{path}", self.url)).header(header::AUTHORIZATION, &self.authorization)
    }

    async fn json<T: DeserializeOwned>(&self, request: RequestBuilder) -> Result<T, String> {
        let answer = request.timeout(Duration::from_secs(20)).send().await.map_err(|e| self.explain(&e))?;
        match answer.status() {
            status if status.is_success() => answer
                .json()
                .await
                .map_err(|_| format!("{} answered, but not like a Jellyfin server.", self.url)),
            StatusCode::UNAUTHORIZED | StatusCode::FORBIDDEN => {
                Err("Jellyfin didn't accept JELLYFIN_API_KEY. Check it in Dashboard > API Keys.".into())
            }
            status => Err(format!("Jellyfin answered with an error ({status}).")),
        }
    }

    /// Sends on the answer as it arrives, without holding it in memory.
    async fn pass_on(&self, mut request: RequestBuilder, headers: &HeaderMap) -> Response {
        for name in [header::RANGE, header::IF_RANGE] {
            if let Some(value) = headers.get(&name) {
                request = request.header(name, value);
            }
        }
        let answer = match request.send().await {
            Ok(answer) => answer,
            Err(e) => {
                let problem = self.explain(&e);
                eprintln!("{problem}");
                return (StatusCode::BAD_GATEWAY, problem).into_response();
            }
        };
        let mut response = Response::builder().status(answer.status());
        for name in [
            header::CONTENT_TYPE,
            header::CONTENT_LENGTH,
            header::CONTENT_RANGE,
            header::ACCEPT_RANGES,
            header::ETAG,
            header::LAST_MODIFIED,
        ] {
            if let Some(value) = answer.headers().get(&name) {
                response = response.header(name, value);
            }
        }
        response
            .body(Body::from_stream(answer.bytes_stream()))
            .unwrap_or_else(|_| StatusCode::BAD_GATEWAY.into_response())
    }

    fn explain(&self, error: &reqwest::Error) -> String {
        let problem = if error.is_timeout() { "took too long to answer" } else { "can't be reached" };
        let hint = if points_at_itself(&self.url) {
            " Inside a container, that address means the container itself. Use the machine's network \
             address, or host.docker.internal."
        } else {
            " Check JELLYFIN_URL, and that this container can reach it."
        };
        format!("The Jellyfin server at {} {problem}.{hint}", self.url)
    }
}

fn points_at_itself(url: &str) -> bool {
    let host = url.split_once("://").map_or(url, |(_, rest)| rest);
    ["localhost", "127.", "[::1]"].iter().any(|start| host.starts_with(start))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn text(value: &str) -> Option<String> {
        Some(value.to_owned())
    }

    #[test]
    fn needs_both_settings_or_neither() {
        assert!(Jellyfin::from_settings(None, None).unwrap().is_none());
        assert!(Jellyfin::from_settings(text("http://jellyfin:8096"), None).is_err());
        assert!(Jellyfin::from_settings(None, text("abc123")).is_err());
        assert!(Jellyfin::from_settings(text("jellyfin:8096"), text("abc123")).is_err());
        let server = Jellyfin::from_settings(text("http://jellyfin:8096/"), text("abc123"));
        assert_eq!(server.unwrap().unwrap().url(), "http://jellyfin:8096");
    }

    #[test]
    fn spots_addresses_that_mean_the_container() {
        assert!(points_at_itself("http://localhost:8096"));
        assert!(points_at_itself("http://127.0.0.1:8096"));
        assert!(!points_at_itself("http://192.168.1.20:8096"));
        assert!(!points_at_itself("http://jellyfin:8096"));
    }

    #[test]
    fn reads_an_item_with_parts_missing() {
        let item: Item =
            serde_json::from_str(r#"{"Id":"a","ImageTags":{},"NormalizationGain":-7.5}"#).unwrap();
        assert_eq!(item.normalization_gain, Some(-7.5));
        assert!(item.image_tags.primary.is_none());
    }
}
