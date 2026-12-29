//! What can be set from outside, through environment variables.

use std::{fs, net::IpAddr, path::PathBuf};

use ipnet::IpNet;

use crate::address;

pub struct Config {
    pub port: u16,
    /// The folder that holds the database and, if none is given, the key.
    pub data: PathBuf,
    /// Fixes the Jellyfin server, so that nobody is asked for an address.
    pub jellyfin_url: Option<String>,
    pub secret: Option<String>,
    /// Whose word is taken for who a visitor is, and whether they use HTTPS.
    pub trusted_proxies: Vec<IpNet>,
}

impl Config {
    /// Reads every setting through `get`, which gives nothing for unset ones.
    pub fn read(get: impl Fn(&str) -> Option<String>) -> Result<Self, String> {
        let secret = match (get("HARMONIOUS_SECRET"), get("HARMONIOUS_SECRET_FILE")) {
            (Some(secret), _) => Some(secret),
            (None, Some(file)) => {
                let text = fs::read_to_string(&file)
                    .map_err(|e| format!("Can't read HARMONIOUS_SECRET_FILE ({file}): {e}"))?;
                Some(text.trim().to_owned())
            }
            (None, None) => None,
        };
        if secret.as_ref().is_some_and(|s| s.len() < 16) {
            return Err("HARMONIOUS_SECRET should be at least 16 characters long.".into());
        }
        Ok(Self {
            port: port(&get)?,
            data: get("HARMONIOUS_DATA").unwrap_or_else(|| "../data".into()).into(),
            jellyfin_url: get("JELLYFIN_URL").map(jellyfin_url).transpose()?,
            secret,
            trusted_proxies: get("HARMONIOUS_TRUSTED_PROXIES")
                .map_or(Ok(Vec::new()), |list| trusted_proxies(&list))?,
        })
    }
}

pub fn port(get: impl Fn(&str) -> Option<String>) -> Result<u16, String> {
    match get("PORT") {
        None => Ok(8080),
        Some(text) => text.parse().map_err(|_| format!("PORT should be a number, not \"{text}\".")),
    }
}

fn jellyfin_url(text: String) -> Result<String, String> {
    match address::candidates(&text).as_slice() {
        [url] => Ok(url.clone()),
        _ => Err(format!(
            "JELLYFIN_URL should be an address that starts with http:// or https://, not \"{text}\"."
        )),
    }
}

/// Addresses such as 172.18.0.5, or ranges such as 172.16.0.0/12, with commas or spaces between.
fn trusted_proxies(list: &str) -> Result<Vec<IpNet>, String> {
    list.split([',', ' '])
        .filter(|part| !part.is_empty())
        .map(|part| {
            let range = part.parse::<IpNet>().ok();
            range.or_else(|| part.parse::<IpAddr>().ok().map(IpNet::from)).ok_or_else(|| {
                format!("HARMONIOUS_TRUSTED_PROXIES should list addresses or ranges, not \"{part}\".")
            })
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn read(settings: &[(&str, &str)]) -> Result<Config, String> {
        Config::read(|name| settings.iter().find(|(n, _)| *n == name).map(|(_, value)| (*value).to_owned()))
    }

    #[test]
    fn nothing_has_to_be_set() {
        let config = read(&[]).unwrap();
        assert_eq!(config.port, 8080);
        assert!(
            config.jellyfin_url.is_none() && config.secret.is_none() && config.trusted_proxies.is_empty()
        );
    }

    #[test]
    fn the_server_address_needs_its_scheme() {
        let config = read(&[("JELLYFIN_URL", "http://jellyfin:8096/")]).unwrap();
        assert_eq!(config.jellyfin_url.as_deref(), Some("http://jellyfin:8096"));
        assert!(read(&[("JELLYFIN_URL", "jellyfin:8096")]).is_err());
        assert!(read(&[("JELLYFIN_URL", "ftp://jellyfin")]).is_err());
    }

    #[test]
    fn proxies_are_addresses_or_ranges() {
        let config = read(&[("HARMONIOUS_TRUSTED_PROXIES", "10.0.0.2, 172.16.0.0/12 ::1")]).unwrap();
        assert_eq!(config.trusted_proxies.len(), 3);
        assert!(read(&[("HARMONIOUS_TRUSTED_PROXIES", "caddy")]).is_err());
    }

    #[test]
    fn a_short_secret_is_refused() {
        assert!(read(&[("HARMONIOUS_SECRET", "hunter2")]).is_err());
    }
}
