//! Harmonious Web: serves the interface and stands between the browser and Jellyfin.
//!
//! This is the W0 prototype. Everything under `/api/test` exists only for its test pages, and goes
//! away once W1 brings real sign-in.

mod jellyfin;
mod pages;
mod range;
mod test_api;
mod tones;

use std::{env, process::ExitCode, time::Duration};

use axum::{Router, routing::get};
use jellyfin::Jellyfin;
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
    let port = port()?;
    let jellyfin = Jellyfin::from_settings(setting("JELLYFIN_URL"), setting("JELLYFIN_API_KEY"))?;
    match &jellyfin {
        Some(server) => println!("Using the Jellyfin server at {}", server.url()),
        None => println!(
            "JELLYFIN_URL and JELLYFIN_API_KEY aren't set: only the built-in test sounds are available"
        ),
    }

    let app = Router::new()
        .route("/api/health", get(|| async { "ok" }))
        .nest("/api/test", test_api::routes(jellyfin))
        .fallback(pages::serve);
    let listener = TcpListener::bind(("0.0.0.0", port))
        .await
        .map_err(|e| format!("Can't listen on port {port}: {e}"))?;
    println!("Harmonious is ready on port {port}");

    // Stops at once when asked to: waiting for open songs to finish would hold up `docker stop`.
    tokio::select! {
        result = axum::serve(listener, app) => result.map_err(|e| e.to_string()),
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
        .get(format!("http://127.0.0.1:{}/api/health", port()?))
        .send()
        .await
        .and_then(reqwest::Response::error_for_status)
        .map(|_| ())
        .map_err(|e| format!("Not healthy: {e}"))
}

fn port() -> Result<u16, String> {
    match setting("PORT") {
        None => Ok(8080),
        Some(text) => text.parse().map_err(|_| format!("PORT should be a number, not \"{text}\".")),
    }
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
