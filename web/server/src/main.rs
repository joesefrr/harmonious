//! Harmonious Web: serves the interface and stands between the browser and Jellyfin.
//!
//! `/api/test` exists only for the W0 test pages.

mod accounts;
mod address;
mod app;
mod config;
mod formats;
mod jellyfin;
mod library;
mod limits;
mod music;
mod pages;
mod playlists;
mod problem;
mod range;
mod settings;
mod store;
mod test_api;
#[cfg(test)]
mod tests;
mod tones;
mod visitor;

use std::{env, net::SocketAddr, process::ExitCode, time::Duration};

use app::App;
use config::Config;
use tokio::{net::TcpListener, signal};

#[tokio::main]
async fn main() -> ExitCode {
    let result = match env::args().nth(1).as_deref() {
        None => serve().await,
        Some("health") => health().await,
        Some(other) => Err(format!("Unknown command \"{other}\". Use no command to start, or \"health\".")),
    };
    match result {
        Ok(()) => ExitCode::SUCCESS,
        Err(problem) => {
            eprintln!("{problem}");
            ExitCode::FAILURE
        }
    }
}

async fn serve() -> Result<(), String> {
    let config = Config::read(setting)?;
    let port = config.port;
    match &config.jellyfin_url {
        Some(url) => println!("Using the Jellyfin server at {url}"),
        None => println!("JELLYFIN_URL isn't set, so visitors choose the Jellyfin server"),
    }
    let service = app::router(App::new(config)?).into_make_service_with_connect_info::<SocketAddr>();
    let listener = TcpListener::bind(("0.0.0.0", port))
        .await
        .map_err(|e| format!("Can't listen on port {port}: {e}"))?;
    println!("Harmonious is ready on port {port}");

    // Stops at once when asked to: waiting for open songs to finish would hold up `docker stop`.
    tokio::select! {
        result = axum::serve(listener, service) => result.map_err(|e| e.to_string()),
        () = asked_to_stop() => Ok(()),
    }
}

/// What Docker's health check runs, as the image has no shell or `curl`.
async fn health() -> Result<(), String> {
    let client = reqwest::Client::builder()
        .no_proxy()
        .timeout(Duration::from_secs(3))
        .build()
        .map_err(|e| e.to_string())?;
    client
        .get(format!("http://127.0.0.1:{}/api/health", config::port(setting)?))
        .send()
        .await
        .and_then(reqwest::Response::error_for_status)
        .map(|_| ())
        .map_err(|e| format!("Not healthy: {e}"))
}

/// An environment variable; compose files pass unset ones as empty text.
fn setting(name: &str) -> Option<String> {
    env::var(name).ok().map(|v| v.trim().to_owned()).filter(|v| !v.is_empty())
}

async fn asked_to_stop() {
    let interrupt = async {
        if signal::ctrl_c().await.is_err() {
            std::future::pending::<()>().await;
        }
    };
    #[cfg(unix)]
    {
        let mut terminate =
            signal::unix::signal(signal::unix::SignalKind::terminate()).expect("can listen for SIGTERM");
        tokio::select! { () = interrupt => {}, _ = terminate.recv() => {} }
    }
    #[cfg(not(unix))]
    interrupt.await;
}
