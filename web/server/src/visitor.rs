//! Who is asking: their address, whether they use HTTPS, and their cookies.

use std::{
    convert::Infallible,
    net::{IpAddr, Ipv4Addr, SocketAddr},
    sync::Arc,
};

use axum::{
    extract::{ConnectInfo, FromRequestParts, Request},
    http::{HeaderMap, HeaderValue, StatusCode, header, request::Parts},
    middleware::Next,
    response::{IntoResponse, Response},
};
use ipnet::IpNet;

use crate::{app::App, store::KEEP_SECONDS};

pub struct Visitor {
    pub ip: IpAddr,
    https: bool,
    /// The cookie of their session, if they have one.
    pub session: Option<String>,
    /// The ID that Jellyfin knows this browser by.
    pub device: Option<String>,
    /// Such as "Firefox on Windows", for Jellyfin's list of devices.
    pub device_name: String,
}

impl Visitor {
    fn new(headers: &HeaderMap, peer: IpAddr, trusted: &[IpNet]) -> Self {
        let is_trusted = |ip: IpAddr| trusted.iter().any(|range| range.contains(&ip));
        let peer = peer.to_canonical();
        let (mut ip, mut https) = (peer, false);
        if is_trusted(peer) {
            https = last(headers, "x-forwarded-proto").is_some_and(|p| p.eq_ignore_ascii_case("https"));
            // Each proxy adds who it heard from at the end. Only as far back as the first one that
            // isn't ours can be believed; the visitor may have made up the rest.
            for text in list(headers, "x-forwarded-for").into_iter().rev() {
                let Some(from) = address(text) else { break };
                ip = from;
                if !is_trusted(from) {
                    break;
                }
            }
        }
        let agent = headers.get(header::USER_AGENT).and_then(|v| v.to_str().ok()).unwrap_or_default();
        Self {
            ip,
            https,
            session: cookie(headers, &cookie_name("session", https)),
            device: cookie(headers, &cookie_name("device", https)),
            device_name: device_name(agent),
        }
    }

    pub fn keep_session(&self, value: &str) -> HeaderValue {
        self.set_cookie("session", value, KEEP_SECONDS)
    }

    pub fn keep_device(&self, id: &str) -> HeaderValue {
        // Browsers keep cookies for 400 days at most.
        self.set_cookie("device", id, 400 * 24 * 60 * 60)
    }

    pub fn forget_session(&self) -> HeaderValue {
        self.set_cookie("session", "", 0)
    }

    fn set_cookie(&self, name: &str, value: &str, seconds: i64) -> HeaderValue {
        let secure = if self.https { "; Secure" } else { "" };
        let name = cookie_name(name, self.https);
        HeaderValue::from_str(&format!(
            "{name}={value}; Path=/; Max-Age={seconds}; HttpOnly; SameSite=Lax{secure}"
        ))
        .expect("our cookies are plain text")
    }
}

impl FromRequestParts<Arc<App>> for Visitor {
    type Rejection = Infallible;

    async fn from_request_parts(parts: &mut Parts, app: &Arc<App>) -> Result<Self, Infallible> {
        let peer = parts.extensions.get::<ConnectInfo<SocketAddr>>();
        let peer = peer.map_or(IpAddr::V4(Ipv4Addr::UNSPECIFIED), |ConnectInfo(address)| address.ip());
        Ok(Self::new(&parts.headers, peer, &app.config.trusted_proxies))
    }
}

/// HTTPS and plain HTTP have cookies of their own. Browsers share cookies between ports, and don't
/// let a plain page replace a secure one, so with one name, signing in at http://nas:8080 would fail
/// after having used https://nas. The prefix makes browsers refuse a cookie that isn't secure.
fn cookie_name(name: &str, https: bool) -> String {
    format!("{}harmonious_{name}", if https { "__Host-" } else { "" })
}

/// All cookies we make are hexadecimal, so anything else is not ours.
fn cookie(headers: &HeaderMap, name: &str) -> Option<String> {
    headers
        .get_all(header::COOKIE)
        .iter()
        .filter_map(|v| v.to_str().ok())
        .flat_map(|v| v.split(';'))
        .filter_map(|pair| pair.trim().split_once('='))
        .find(|(n, _)| *n == name)
        .map(|(_, value)| value.to_owned())
        .filter(|value| value.len() == 64 && value.bytes().all(|b| b.is_ascii_hexdigit()))
}

/// The parts of a header that holds a list, which may also be sent several times.
fn list<'a>(headers: &'a HeaderMap, name: &str) -> Vec<&'a str> {
    let values = headers.get_all(name).iter().filter_map(|v| v.to_str().ok());
    values.flat_map(|v| v.split(',')).map(str::trim).collect()
}

fn last<'a>(headers: &'a HeaderMap, name: &str) -> Option<&'a str> {
    list(headers, name).pop()
}

/// An address as proxies write it, some with a port.
fn address(text: &str) -> Option<IpAddr> {
    let plain = text.parse::<IpAddr>().ok();
    plain.or_else(|| text.parse::<SocketAddr>().ok().map(|a| a.ip())).map(|ip| ip.to_canonical())
}

fn device_name(agent: &str) -> String {
    let first = |names: &[(&str, &'static str)]| {
        names.iter().find(|(sign, _)| agent.contains(sign)).map(|(_, name)| *name)
    };
    // Most browsers also claim to be the ones further down, so the order matters.
    let browser = first(&[
        ("Edg", "Edge"),
        ("OPR/", "Opera"),
        ("SamsungBrowser", "Samsung Internet"),
        ("Firefox", "Firefox"),
        ("FxiOS", "Firefox"),
        ("Chrome", "Chrome"),
        ("CriOS", "Chrome"),
        ("Safari", "Safari"),
    ]);
    let system = first(&[
        ("iPhone", "iPhone"),
        ("iPad", "iPad"),
        ("Android", "Android"),
        ("Windows", "Windows"),
        ("Mac OS X", "Mac"),
        ("CrOS", "ChromeOS"),
        ("Linux", "Linux"),
    ]);
    match (browser, system) {
        (Some(browser), Some(system)) => format!("{browser} on {system}"),
        (browser, system) => browser.or(system).unwrap_or("Web browser").to_owned(),
    }
}

/// Refuses requests that change something when another site's page sent them.
pub async fn only_our_pages(request: Request, next: Next) -> Response {
    if request.method().is_safe() || from_our_page(request.headers()) {
        next.run(request).await
    } else {
        (StatusCode::FORBIDDEN, "That request came from another site.").into_response()
    }
}

fn from_our_page(headers: &HeaderMap) -> bool {
    let text = |name: &str| headers.get(name).and_then(|v| v.to_str().ok());
    // The browser's own verdict, which it gives on HTTPS and localhost only.
    if let Some(site) = text("sec-fetch-site") {
        return site == "same-origin";
    }
    match text("origin") {
        Some(origin) => origin.split_once("://").is_some_and(|(_, host)| Some(host) == text("host")),
        // Every browser sends one of the two, so this isn't one, and has no cookies to misuse.
        None => true,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn headers(list: &[(&'static str, &'static str)]) -> HeaderMap {
        list.iter()
            .map(|(name, value)| (header::HeaderName::from_static(name), HeaderValue::from_static(value)))
            .collect()
    }

    fn visitor(list: &[(&'static str, &'static str)], peer: &str) -> Visitor {
        Visitor::new(&headers(list), peer.parse().unwrap(), &["10.0.0.0/8".parse().unwrap()])
    }

    #[test]
    fn only_trusted_proxies_are_believed() {
        let claims = [("x-forwarded-for", "1.1.1.1, 2.2.2.2, 10.0.0.9"), ("x-forwarded-proto", "https")];
        let direct = visitor(&claims, "3.3.3.3");
        assert_eq!((direct.ip.to_string().as_str(), direct.https), ("3.3.3.3", false));
        // 1.1.1.1 is what the visitor claimed; 2.2.2.2 is who our proxy heard from.
        let behind = visitor(&claims, "10.0.0.2");
        assert_eq!((behind.ip.to_string().as_str(), behind.https), ("2.2.2.2", true));
    }

    #[test]
    fn cookies_are_secure_over_https_only() {
        let plain = visitor(&[], "3.3.3.3").keep_session("ab");
        assert!(plain.to_str().unwrap().starts_with("harmonious_session=ab;"));
        assert!(!plain.to_str().unwrap().contains("Secure"));
        let secure = visitor(&[("x-forwarded-proto", "https")], "10.0.0.2").keep_session("ab");
        assert!(secure.to_str().unwrap().starts_with("__Host-harmonious_session=ab;"));
        assert!(secure.to_str().unwrap().ends_with("; Secure"));
    }

    #[test]
    fn other_sites_cannot_change_anything() {
        assert!(from_our_page(&headers(&[("origin", "http://nas:8080"), ("host", "nas:8080")])));
        assert!(!from_our_page(&headers(&[("origin", "http://evil.example"), ("host", "nas:8080")])));
        assert!(!from_our_page(&headers(&[("origin", "null"), ("host", "nas:8080")])));
        assert!(!from_our_page(&headers(&[("sec-fetch-site", "cross-site")])));
        // Some proxies change the host, but the browser still knows.
        assert!(from_our_page(&headers(&[
            ("sec-fetch-site", "same-origin"),
            ("origin", "https://music.example"),
            ("host", "harmonious:8080"),
        ])));
    }

    #[test]
    fn browsers_are_named() {
        let edge = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) \
                    Chrome/140.0.0.0 Safari/537.36 Edg/140.0.0.0";
        assert_eq!(device_name(edge), "Edge on Windows");
        assert_eq!(device_name("curl/8"), "Web browser");
    }
}
