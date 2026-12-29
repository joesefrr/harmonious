//! Signing in from start to finish: real requests to Harmonious, with an invented Jellyfin behind it.

use std::{
    collections::{HashMap, HashSet},
    env, fs,
    net::SocketAddr,
    path::PathBuf,
    sync::{Arc, Mutex},
};

use axum::{
    Json, Router,
    extract::{Path, Query, State},
    http::{HeaderMap, Method, StatusCode, Uri, header},
    response::{IntoResponse, Response},
    routing::{get, post},
};
use reqwest::Client;
use serde_json::{Value, json};
use tokio::{net::TcpListener, task::JoinHandle};

use crate::{app, app::App, config::Config, range, store::random_id};

const SONG: &str = "0123456789abcdef0123456789abcdef";
const OTHER: &str = "fedcba9876543210fedcba9876543210";

/// A folder of its own for one test, deleted afterwards.
pub struct Folder(pub PathBuf);

impl Folder {
    pub fn new() -> Self {
        let path = env::temp_dir().join(format!("harmonious-test-{}", random_id()));
        fs::create_dir_all(&path).unwrap();
        Self(path)
    }
}

impl Drop for Folder {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.0);
    }
}

/// Listens on a free port of this machine.
async fn listen(router: Router) -> (String, JoinHandle<()>) {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let url = format!("http://{}", listener.local_addr().unwrap());
    let service = router.into_make_service_with_connect_info::<SocketAddr>();
    (url, tokio::spawn(async move { axum::serve(listener, service).await.unwrap() }))
}

/// As much of Jellyfin as signing in needs. Like the real one, it allows one token per user and
/// device.
#[derive(Default)]
struct Fake {
    /// Token to user and device.
    tokens: HashMap<String, (String, String)>,
    approved: HashSet<String>,
    codes: u32,
    /// What Harmonious said and asked about music: the path, with the query or body.
    heard: Vec<(String, Value)>,
}

type Shared = State<Arc<Mutex<Fake>>>;

/// One value of the Authorization header.
fn part(headers: &HeaderMap, name: &str) -> String {
    let all = headers[header::AUTHORIZATION].to_str().unwrap();
    let start = all.split_once(&format!(" {name}=\"")).map(|(_, rest)| rest);
    start.and_then(|rest| rest.split_once('"')).map(|(value, _)| value.to_owned()).unwrap_or_default()
}

impl Fake {
    fn let_in(&mut self, user: &str, headers: &HeaderMap) -> Response {
        let owner = (user.to_owned(), part(headers, "DeviceId"));
        self.tokens.retain(|_, other| *other != owner);
        let token = random_id();
        self.tokens.insert(token.clone(), owner);
        Json(json!({ "User": { "Id": format!("id-{user}"), "Name": user }, "AccessToken": token }))
            .into_response()
    }
}

async fn password(State(fake): Shared, headers: HeaderMap, Json(body): Json<Value>) -> Response {
    if body["Pw"] != "right" {
        return StatusCode::UNAUTHORIZED.into_response();
    }
    fake.lock().unwrap().let_in(body["Username"].as_str().unwrap(), &headers)
}

async fn me(State(fake): Shared, headers: HeaderMap) -> StatusCode {
    let known = fake.lock().unwrap().tokens.contains_key(&part(&headers, "Token"));
    if known { StatusCode::OK } else { StatusCode::UNAUTHORIZED }
}

async fn logout(State(fake): Shared, headers: HeaderMap) -> StatusCode {
    fake.lock().unwrap().tokens.remove(&part(&headers, "Token"));
    StatusCode::NO_CONTENT
}

async fn initiate(State(fake): Shared) -> Json<Value> {
    let mut fake = fake.lock().unwrap();
    fake.codes += 1;
    Json(json!({ "Code": "123456", "Secret": format!("secret{}", fake.codes), "Authenticated": false }))
}

async fn approval(State(fake): Shared, Query(query): Query<HashMap<String, String>>) -> Json<Value> {
    Json(json!({ "Authenticated": fake.lock().unwrap().approved.contains(&query["secret"]) }))
}

async fn quick(State(fake): Shared, headers: HeaderMap, Json(body): Json<Value>) -> Response {
    let mut fake = fake.lock().unwrap();
    if !fake.approved.remove(body["Secret"].as_str().unwrap()) {
        return StatusCode::UNAUTHORIZED.into_response();
    }
    fake.let_in("ann", &headers)
}

async fn items() -> Json<Value> {
    let song = |id: &str, codec: &str| {
        json!({
            "Id": id, "Name": codec, "RunTimeTicks": 1_800_000_000,
            "MediaSources": [{ "Container": codec, "MediaStreams": [{ "Type": "Audio", "Codec": codec }] }],
        })
    };
    Json(json!({ "Items": [song(SONG, "flac"), song(OTHER, "ape")], "TotalRecordCount": 2 }))
}

/// Only one of the songs has lyrics.
async fn lyrics(Path(id): Path<String>) -> Response {
    if id != SONG {
        return StatusCode::NOT_FOUND.into_response();
    }
    Json(json!({ "Metadata": {}, "Lyrics": [{ "Text": "One", "Start": 15_000_000 }] })).into_response()
}

async fn mix(State(fake): Shared, uri: Uri, Query(query): Query<HashMap<String, String>>) -> Json<Value> {
    fake.lock().unwrap().heard.push((uri.path().to_owned(), json!(query)));
    items().await
}

async fn favorite(State(fake): Shared, method: Method, uri: Uri) -> Json<Value> {
    fake.lock().unwrap().heard.push((uri.path().to_owned(), json!(method.as_str())));
    Json(json!({ "IsFavorite": method == Method::POST }))
}

async fn sound(
    State(fake): Shared,
    uri: Uri,
    Query(query): Query<HashMap<String, String>>,
    headers: HeaderMap,
) -> Response {
    fake.lock().unwrap().heard.push((uri.path().to_owned(), json!(query)));
    range::respond(&headers, "audio/flac", b"0123456789".to_vec())
}

async fn new_playlist(State(fake): Shared, uri: Uri, Json(body): Json<Value>) -> Json<Value> {
    fake.lock().unwrap().heard.push((uri.path().to_owned(), body));
    Json(json!({ "Id": OTHER }))
}

/// Like the real one, it refuses to change a playlist that isn't the visitor's.
async fn more_songs(
    State(fake): Shared,
    uri: Uri,
    Path(id): Path<String>,
    Query(query): Query<HashMap<String, String>>,
) -> StatusCode {
    fake.lock().unwrap().heard.push((uri.path().to_owned(), json!(query)));
    if id == OTHER { StatusCode::NO_CONTENT } else { StatusCode::FORBIDDEN }
}

async fn told(State(fake): Shared, uri: Uri, Json(body): Json<Value>) -> StatusCode {
    fake.lock().unwrap().heard.push((uri.path().to_owned(), body));
    StatusCode::NO_CONTENT
}

async fn fake_jellyfin(version: &'static str) -> (String, Arc<Mutex<Fake>>) {
    let fake = Arc::new(Mutex::new(Fake::default()));
    let info = json!({
        "Id": "server", "ServerName": "Living room", "Version": version, "ProductName": "Jellyfin Server"
    });
    let router = Router::new()
        .route("/System/Info/Public", get(|| async move { Json(info) }))
        .route("/QuickConnect/Enabled", get(|| async { Json(true) }))
        .route("/QuickConnect/Initiate", post(initiate))
        .route("/QuickConnect/Connect", get(approval))
        .route("/Users/AuthenticateByName", post(password))
        .route("/Users/AuthenticateWithQuickConnect", post(quick))
        .route("/Users/Me", get(me))
        .route("/Sessions/Logout", post(logout))
        .route("/Items", get(items))
        .route("/UserFavoriteItems/{id}", post(favorite).delete(favorite))
        .route("/Audio/{id}/{file}", get(sound))
        .route("/Audio/{id}/Lyrics", get(lyrics))
        .route("/Songs/{id}/InstantMix", get(mix))
        .route("/Playlists", post(new_playlist))
        .route("/Playlists/{id}/Items", post(more_songs))
        .route("/Sessions/Playing", post(told))
        .route("/Sessions/Playing/{what}", post(told))
        .with_state(fake.clone());
    (listen(router).await.0, fake)
}

/// Harmonious itself, trusting proxies on this machine.
async fn harmonious(folder: &Folder, jellyfin: Option<&str>) -> (String, JoinHandle<()>) {
    let config = Config {
        port: 0,
        data: folder.0.clone(),
        jellyfin_url: jellyfin.map(str::to_owned),
        secret: None,
        trusted_proxies: vec!["127.0.0.0/8".parse().unwrap()],
    };
    listen(app::router(App::new(config).unwrap())).await
}

/// Keeps cookies as a browser does. With `https`, it seems to come through a proxy.
#[derive(Default)]
struct Browser {
    client: Client,
    cookies: HashMap<String, String>,
    https: bool,
}

impl Browser {
    async fn send(&mut self, request: reqwest::RequestBuilder) -> (StatusCode, Value) {
        let cookies: Vec<String> =
            self.cookies.iter().map(|(name, value)| format!("{name}={value}")).collect();
        let mut request = request.header(header::COOKIE, cookies.join("; "));
        if self.https {
            request = request.header("X-Forwarded-Proto", "https").header("X-Forwarded-For", "203.0.113.7");
        }
        let answer = request.send().await.unwrap();
        for cookie in answer.headers().get_all(header::SET_COOKIE) {
            let cookie = cookie.to_str().unwrap();
            assert!(cookie.contains("; HttpOnly; SameSite=Lax"));
            assert_eq!(cookie.contains("; Secure"), self.https);
            let (name, value) = cookie.split_once(';').unwrap().0.split_once('=').unwrap();
            if value.is_empty() {
                self.cookies.remove(name);
            } else {
                self.cookies.insert(name.to_owned(), value.to_owned());
            }
        }
        let status = answer.status();
        let text = answer.text().await.unwrap();
        (status, serde_json::from_str(&text).unwrap_or(Value::String(text)))
    }

    async fn post(&mut self, url: String, body: Value) -> (StatusCode, Value) {
        let request = self.client.post(url).json(&body);
        self.send(request).await
    }

    async fn sign_in(&mut self, server: &str, user: &str, password: &str) -> StatusCode {
        let body = json!({ "address": null, "userName": user, "password": password });
        self.post(format!("{server}/api/sign-in"), body).await.0
    }

    /// The name of who is signed in.
    async fn who(&mut self, server: &str) -> Option<String> {
        let request = self.client.get(format!("{server}/api/status"));
        let (status, answer) = self.send(request).await;
        assert_eq!(status, StatusCode::OK);
        answer["account"]["userName"].as_str().map(str::to_owned)
    }
}

#[tokio::test]
async fn two_people_stay_signed_in_after_a_restart() {
    let folder = Folder::new();
    let (jellyfin, _) = fake_jellyfin("10.11.3").await;
    let (server, running) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    let mut bo = Browser { https: true, ..Browser::default() };
    assert_eq!(ann.sign_in(&server, "ann", "right").await, StatusCode::OK);
    assert_eq!(bo.sign_in(&server, "bo", "right").await, StatusCode::OK);
    running.abort();
    let _ = running.await;

    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    assert_eq!(ann.who(&server).await.as_deref(), Some("ann"));
    assert_eq!(bo.who(&server).await.as_deref(), Some("bo"));

    ann.post(format!("{server}/api/sign-out"), json!({})).await;
    assert_eq!(ann.who(&server).await, None);
    assert_eq!(bo.who(&server).await.as_deref(), Some("bo"));
}

#[tokio::test]
async fn an_old_cookie_is_useless_after_signing_out() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    ann.sign_in(&server, "ann", "right").await;
    let kept = ann.cookies.clone();
    ann.post(format!("{server}/api/sign-out"), json!({})).await;
    assert!(fake.lock().unwrap().tokens.is_empty());
    ann.cookies = kept;
    assert_eq!(ann.who(&server).await, None);
}

#[tokio::test]
async fn signing_in_twice_on_one_browser_keeps_the_newer_one() {
    let folder = Folder::new();
    let (jellyfin, _) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut browser = Browser::default();
    for user in ["ann", "ann", "bo"] {
        browser.sign_in(&server, user, "right").await;
        assert_eq!(browser.who(&server).await.as_deref(), Some(user));
    }
}

#[tokio::test]
async fn jellyfin_can_end_a_session() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    ann.sign_in(&server, "ann", "right").await;
    fake.lock().unwrap().tokens.clear();
    assert_eq!(ann.who(&server).await, None);
    assert!(!ann.cookies.contains_key("harmonious_session"));
}

#[tokio::test]
async fn quick_connect_waits_for_approval() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, None).await;
    let mut browser = Browser::default();
    let (_, found) = browser.post(format!("{server}/api/server"), json!({ "address": jellyfin })).await;
    assert_eq!(
        found,
        json!({ "address": jellyfin, "name": "Living room", "quickConnect": true, "encrypted": false })
    );

    let (_, code) = browser.post(format!("{server}/api/quick-connect"), json!({ "address": jellyfin })).await;
    assert_eq!(code["code"], "123456");
    let check = format!("{server}/api/quick-connect/{}", code["id"].as_str().unwrap());
    assert_eq!(browser.post(check.clone(), json!({})).await, (StatusCode::OK, Value::Null));

    fake.lock().unwrap().approved.insert("secret1".into());
    assert_eq!(browser.post(check.clone(), json!({})).await.1["userName"], "ann");
    assert_eq!(browser.who(&server).await.as_deref(), Some("ann"));
    assert_eq!(browser.post(check, json!({})).await.0, StatusCode::GONE);
}

#[tokio::test]
async fn guessing_passwords_is_slowed_down() {
    let folder = Folder::new();
    let (jellyfin, _) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut guesser = Browser::default();
    for _ in 0..10 {
        assert_eq!(guesser.sign_in(&server, "ann", "wrong").await, StatusCode::UNAUTHORIZED);
    }
    assert_eq!(guesser.sign_in(&server, "ann", "right").await, StatusCode::TOO_MANY_REQUESTS);
    // Someone else behind the same proxy isn't held up.
    let mut other = Browser { https: true, ..Browser::default() };
    assert_eq!(other.sign_in(&server, "ann", "right").await, StatusCode::OK);
}

#[tokio::test]
async fn old_servers_and_wrong_addresses_are_explained() {
    let folder = Folder::new();
    let (old, _) = fake_jellyfin("10.8.13").await;
    let (server, _) = harmonious(&folder, None).await;
    let mut browser = Browser::default();
    let mut find = async |address: &str| {
        browser.post(format!("{server}/api/server"), json!({ "address": address })).await.1.to_string()
    };
    assert!(find(&old).await.contains("needs 10.9 or newer"));
    assert!(find("my server").await.contains("doesn't look like"));
    assert!(find("http://127.0.0.1:1").await.contains("instead of localhost"));
}

#[tokio::test]
async fn other_sites_are_refused_and_pages_protected() {
    let folder = Folder::new();
    let (server, _) = harmonious(&folder, None).await;
    let client = Client::new();
    let request = client.post(format!("{server}/api/sign-out")).header("Origin", "http://evil.example");
    let answer = request.send().await.unwrap();
    assert_eq!(answer.status(), StatusCode::FORBIDDEN);
    assert!(answer.headers().contains_key(header::CONTENT_SECURITY_POLICY));
    let cover = format!("{server}/api/test/cover/0123456789abcdef0123456789abcdef");
    assert_eq!(client.get(cover).send().await.unwrap().status(), StatusCode::UNAUTHORIZED);
}

#[tokio::test]
async fn songs_play_as_they_are_or_converted() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    let request = ann.client.get(format!("{server}/api/songs/{SONG}/file"));
    assert_eq!(ann.send(request).await.0, StatusCode::UNAUTHORIZED);
    ann.sign_in(&server, "ann", "right").await;

    let request = ann.client.get(format!("{server}/api/albums/{OTHER}/songs?can=mp3/mp3,flac/flac"));
    let (_, songs) = ann.send(request).await;
    assert_eq!((&songs[0]["direct"], &songs[1]["direct"]), (&json!(true), &json!(false)));
    assert_eq!(songs[0]["seconds"], 180.0);

    let request = ann.client.get(format!("{server}/api/songs/{SONG}/file")).header("Range", "bytes=2-4");
    assert_eq!(ann.send(request).await, (StatusCode::PARTIAL_CONTENT, json!(234)));

    // Twice, as Jellyfin has to be asked for two separate streams.
    for _ in 0..2 {
        let request = ann.client.get(format!("{server}/api/songs/{OTHER}/converted?from=12.5"));
        assert_eq!(ann.send(request).await.0, StatusCode::OK);
    }
    let request = ann.client.get(format!("{server}/api/songs/{SONG}/converted?kbps=128"));
    assert_eq!(ann.send(request).await.0, StatusCode::OK);
    let heard = fake.lock().unwrap().heard.clone();
    assert_eq!(heard[1].1["audioBitRate"], "320000");
    assert_eq!(heard[3].1["audioBitRate"], "128000");
    assert_eq!(heard[0].1["static"], "true");
    assert_eq!(heard[1].0, format!("/Audio/{OTHER}/stream.mp3"));
    assert_eq!(heard[1].1["startTimeTicks"], "125000000");
    assert_ne!(heard[1].1["playSessionId"], heard[2].1["playSessionId"]);
}

#[tokio::test]
async fn the_library_can_be_browsed() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    let songs = format!("{server}/api/library?list=songs&start=0&limit=60&sort=artist&can=flac/flac");
    let request = ann.client.get(&songs);
    assert_eq!(ann.send(request).await.0, StatusCode::UNAUTHORIZED);
    ann.sign_in(&server, "ann", "right").await;

    let request = ann.client.get(&songs);
    let (status, page) = ann.send(request).await;
    assert_eq!((status, &page["total"]), (StatusCode::OK, &json!(2)));
    let first = &page["items"][0];
    assert_eq!((&first["kind"], &first["song"]["direct"]), (&json!("song"), &json!(true)));

    let request = ann.client.get(format!("{server}/api/library?list=album-songs&of=nonsense"));
    assert_eq!(ann.send(request).await.0, StatusCode::BAD_REQUEST);

    for favorite in [true, false] {
        let body = json!({ "favorite": favorite });
        let (status, _) = ann.post(format!("{server}/api/favorites/{SONG}"), body).await;
        assert_eq!(status, StatusCode::NO_CONTENT);
    }
    let path = format!("/UserFavoriteItems/{SONG}");
    let heard = fake.lock().unwrap().heard.clone();
    assert_eq!(heard, [(path.clone(), json!("POST")), (path, json!("DELETE"))]);
}

#[tokio::test]
async fn the_player_gets_lyrics_and_similar_songs() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    let words = format!("{server}/api/songs/{SONG}/lyrics");
    let request = ann.client.get(&words);
    assert_eq!(ann.send(request).await.0, StatusCode::UNAUTHORIZED);
    ann.sign_in(&server, "ann", "right").await;

    let request = ann.client.get(&words);
    assert_eq!(ann.send(request).await.1, json!([{ "text": "One", "startMs": 1500.0 }]));
    let request = ann.client.get(format!("{server}/api/songs/{OTHER}/lyrics"));
    assert_eq!(ann.send(request).await, (StatusCode::OK, json!([])));

    let request = ann.client.get(format!("{server}/api/songs/{SONG}/similar?limit=9000&can=flac/flac"));
    let (_, songs) = ann.send(request).await;
    assert_eq!((&songs[0]["song"]["direct"], &songs[1]["song"]["direct"]), (&json!(true), &json!(false)));
    let heard = fake.lock().unwrap().heard.clone();
    assert_eq!(heard[0].0, format!("/Songs/{SONG}/InstantMix"));
    assert_eq!(heard[0].1["limit"], "500");
}

#[tokio::test]
async fn playlists_can_be_made_and_added_to() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    let playlists = format!("{server}/api/playlists");
    let wanted = json!({ "name": " Late drive ", "songs": [SONG] });
    assert_eq!(ann.post(playlists.clone(), wanted.clone()).await.0, StatusCode::UNAUTHORIZED);
    ann.sign_in(&server, "ann", "right").await;

    assert_eq!(ann.post(playlists.clone(), wanted).await, (StatusCode::OK, json!({ "id": OTHER })));
    let nameless = json!({ "name": " ", "songs": [] });
    assert_eq!(ann.post(playlists.clone(), nameless).await.0, StatusCode::BAD_REQUEST);

    let more = json!({ "songs": vec![SONG; 150] });
    let (status, _) = ann.post(format!("{playlists}/{OTHER}/songs"), more.clone()).await;
    assert_eq!(status, StatusCode::NO_CONTENT);
    let (status, _) = ann.post(format!("{playlists}/{SONG}/songs"), more).await;
    assert_eq!(status, StatusCode::FORBIDDEN);
    let strange = json!({ "songs": ["../x"] });
    assert_eq!(ann.post(format!("{playlists}/{OTHER}/songs"), strange).await.0, StatusCode::BAD_REQUEST);

    let heard = fake.lock().unwrap().heard.clone();
    assert_eq!(heard[0].0, "/Playlists");
    assert_eq!((&heard[0].1["Name"], &heard[0].1["Ids"]), (&json!("Late drive"), &json!([SONG])));
    assert_eq!((&heard[0].1["UserId"], &heard[0].1["IsPublic"]), (&json!("id-ann"), &json!(false)));
    // In two parts, so that the address isn't too long, and then the one that was refused.
    let counts: Vec<usize> =
        heard[1..].iter().map(|(_, query)| query["ids"].as_str().unwrap().split(',').count()).collect();
    assert_eq!(counts, [100, 50, 100]);
}

#[tokio::test]
async fn settings_follow_a_person_to_another_browser() {
    let folder = Folder::new();
    let (jellyfin, _) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let (settings, picture) = (format!("{server}/api/settings"), format!("{server}/api/picture"));
    let (mut desk, mut phone, mut bo) = (Browser::default(), Browser::default(), Browser::default());
    assert_eq!(desk.post(settings.clone(), json!({ "round": 50 })).await.0, StatusCode::UNAUTHORIZED);
    desk.sign_in(&server, "ann", "right").await;
    phone.sign_in(&server, "ann", "right").await;
    bo.sign_in(&server, "bo", "right").await;

    assert_eq!(desk.post(settings.clone(), json!({ "round": 50 })).await.0, StatusCode::NO_CONTENT);
    let request = phone.client.get(&settings);
    assert_eq!(phone.send(request).await, (StatusCode::OK, json!({ "round": 50 })));
    let request = bo.client.get(&settings);
    assert_eq!(bo.send(request).await, (StatusCode::OK, json!({})));

    let request = desk.client.post(&picture).body("<svg></svg>");
    assert_eq!(desk.send(request).await.0, StatusCode::BAD_REQUEST);
    let request = desk.client.post(&picture).body(b"\xFF\xD8\xFF rest".to_vec());
    assert_eq!(desk.send(request).await.0, StatusCode::NO_CONTENT);
    let request = phone.client.get(&picture);
    assert_eq!(phone.send(request).await.0, StatusCode::OK);
    let request = bo.client.get(&picture);
    assert_eq!(bo.send(request).await.0, StatusCode::NOT_FOUND);
}

#[tokio::test]
async fn plays_are_reported() {
    let folder = Folder::new();
    let (jellyfin, fake) = fake_jellyfin("10.11.3").await;
    let (server, _) = harmonious(&folder, Some(&jellyfin)).await;
    let mut ann = Browser::default();
    ann.sign_in(&server, "ann", "right").await;
    for moment in ["start", "progress", "stop"] {
        let body = json!({
            "moment": moment, "songId": SONG, "seconds": 1.5, "paused": false, "converted": true
        });
        assert_eq!(ann.post(format!("{server}/api/playing"), body).await.0, StatusCode::NO_CONTENT);
    }
    let heard = fake.lock().unwrap().heard.clone();
    let paths: Vec<&str> = heard.iter().map(|(path, _)| path.as_str()).collect();
    assert_eq!(paths, ["/Sessions/Playing", "/Sessions/Playing/Progress", "/Sessions/Playing/Stopped"]);
    assert_eq!(heard[0].1["ItemId"], SONG);
    assert_eq!(heard[0].1["PositionTicks"], 15_000_000);
    assert_eq!(heard[0].1["PlayMethod"], "Transcode");
}
