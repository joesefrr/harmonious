//! What all requests share, and which code answers which address.

use std::{sync::Arc, time::Duration};

use axum::{
    Router,
    http::{HeaderValue, header},
    middleware,
    response::Response,
    routing::get,
};

use crate::{
    accounts::{self, Waiting},
    config::Config,
    jellyfin::Jellyfin,
    library,
    limits::Limiter,
    music, pages, playlists, settings,
    store::Store,
    test_api, visitor,
};

const FIVE_MINUTES: Duration = Duration::from_secs(5 * 60);

/// The page may only use what we serve. Styles are also written into the page by Svelte, and
/// "data:" pictures are how the glass bends light.
const CONTENT_POLICY: &str = "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; \
     base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

pub struct App {
    pub config: Config,
    pub store: Store,
    pub jellyfin: Jellyfin,
    /// Wrong passwords.
    pub guesses: Limiter,
    /// Typed server addresses and Quick Connect codes, which make us contact other machines.
    pub lookups: Limiter,
    pub waiting: Waiting,
}

impl App {
    pub fn new(config: Config) -> Result<Arc<Self>, String> {
        Ok(Arc::new(Self {
            store: Store::open(&config.data, config.secret.as_deref(), config.jellyfin_url.as_deref())?,
            jellyfin: Jellyfin::new()?,
            guesses: Limiter::new(10, FIVE_MINUTES),
            lookups: Limiter::new(30, FIVE_MINUTES),
            waiting: Waiting::default(),
            config,
        }))
    }
}

pub fn router(app: Arc<App>) -> Router {
    let api = accounts::routes()
        .merge(music::routes())
        .merge(library::routes())
        .merge(playlists::routes())
        .merge(settings::routes())
        .nest("/test", test_api::routes())
        .route("/health", get(|| async { "ok" }))
        .layer(middleware::from_fn(visitor::only_our_pages));
    Router::new()
        .nest("/api", api)
        .fallback(pages::serve)
        .layer(middleware::map_response(protect))
        .with_state(app)
}

async fn protect(mut response: Response) -> Response {
    let headers = response.headers_mut();
    headers.insert(header::CONTENT_SECURITY_POLICY, HeaderValue::from_static(CONTENT_POLICY));
    headers.insert(header::X_CONTENT_TYPE_OPTIONS, HeaderValue::from_static("nosniff"));
    headers.insert(header::REFERRER_POLICY, HeaderValue::from_static("same-origin"));
    response
}
