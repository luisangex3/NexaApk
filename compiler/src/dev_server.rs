use std::{
    fs,
    io::{Read, Write},
    net::{TcpListener, TcpStream},
    path::{Component, Path, PathBuf},
};

use crate::project::{self, Project};

const MAX_REQUEST_BYTES: usize = 16 * 1024;

pub fn serve(path: &str) -> Result<(), String> {
    let project = project::load_project(path)?;
    project::build_project(&project)?;
    let initial = project::fingerprint(&project)?;
    let address = format!("127.0.0.1:{}", project.port);
    let listener = TcpListener::bind(&address)
        .map_err(|error| format!("cannot start CS dev server at {address}: {error}"))?;
    eprintln!("CS Web development server");
    eprintln!("  Local: http://{address}");
    eprintln!("  Project: {}", project.root.display());
    eprintln!("  Press Ctrl+C to stop.");

    let mut current_fingerprint = initial;
    for incoming in listener.incoming() {
        match incoming {
            Ok(mut stream) => {
                let next = project::fingerprint(&project)?;
                if next != current_fingerprint {
                    project::build_project(&project)?;
                    current_fingerprint = next;
                    eprintln!("CS Web: changes detected, rebuilt.");
                }
                if let Err(error) = handle_request(&mut stream, &project, &current_fingerprint) {
                    eprintln!("CS dev server: {error}");
                }
            }
            Err(error) => eprintln!("CS dev server: connection error: {error}"),
        }
    }
    Ok(())
}

fn handle_request(stream: &mut TcpStream, project: &Project, fingerprint: &str) -> Result<(), String> {
    let mut request = Vec::new();
    let mut chunk = [0_u8; 1024];
    loop {
        let count = stream.read(&mut chunk).map_err(|error| format!("request read failed: {error}"))?;
        if count == 0 { break; }
        request.extend_from_slice(&chunk[..count]);
        if request.len() > MAX_REQUEST_BYTES {
            return write_response(stream, "413 Payload Too Large", "text/plain; charset=utf-8", b"Request too large", false);
        }
        if request.windows(4).any(|window| window == b"\r\n\r\n") { break; }
    }
    let request_text = String::from_utf8_lossy(&request);
    let first_line = request_text.lines().next().unwrap_or("");
    let mut parts = first_line.split_whitespace();
    let method = parts.next().unwrap_or("");
    let target = parts.next().unwrap_or("");
    if !matches!(method, "GET" | "HEAD") {
        return write_response(stream, "405 Method Not Allowed", "text/plain; charset=utf-8", b"Method not allowed", method == "HEAD");
    }
    if target.is_empty() || !target.starts_with('/') {
        return write_response(stream, "400 Bad Request", "text/plain; charset=utf-8", b"Bad request", method == "HEAD");
    }

    let raw_path = target.split('?').next().unwrap_or("/");
    if raw_path == "/__cs_reload" {
        return write_response(stream, "200 OK", "text/plain; charset=utf-8", fingerprint.as_bytes(), method == "HEAD");
    }
    let relative = match decode_relative_path(raw_path) {
        Ok(path) => path,
        Err(_) => return write_response(stream, "400 Bad Request", "text/plain; charset=utf-8", b"Invalid path", method == "HEAD"),
    };
    let mut file_path = project.output.join(relative);
    if raw_path.ends_with('/') || file_path.is_dir() { file_path.push("index.html"); }

    let canonical_root = fs::canonicalize(&project.output)
        .map_err(|error| format!("cannot resolve build folder: {error}"))?;
    let canonical_file = match fs::canonicalize(&file_path) {
        Ok(path) => path,
        Err(_) => return write_response(stream, "404 Not Found", "text/plain; charset=utf-8", b"Not found", method == "HEAD"),
    };
    if !canonical_file.starts_with(&canonical_root) || !canonical_file.is_file() {
        return write_response(stream, "404 Not Found", "text/plain; charset=utf-8", b"Not found", method == "HEAD");
    }
    let mut body = fs::read(&canonical_file)
        .map_err(|error| format!("cannot read requested file: {error}"))?;
    let mime = content_type(&canonical_file);
    if mime == "text/html; charset=utf-8" {
        let html = String::from_utf8_lossy(&body).into_owned();
        let script = format!(
            "\n<script>(()=>{{const version=\"{fingerprint}\";setInterval(async()=>{{try{{const r=await fetch('/__cs_reload',{{cache:'no-store'}});const next=await r.text();if(next!==version)location.reload();}}catch(_e){{}}}},1000);}})();</script>\n"
        );
        if let Some(position) = html.to_ascii_lowercase().rfind("</body>") {
            let mut updated = html.to_string();
            updated.insert_str(position, &script);
            body = updated.into_bytes();
        }
    }
    write_response(stream, "200 OK", mime, &body, method == "HEAD")
}

fn decode_relative_path(raw: &str) -> Result<PathBuf, ()> {
    let mut decoded = Vec::with_capacity(raw.len());
    let bytes = raw.as_bytes();
    let mut index = 0;
    while index < bytes.len() {
        if bytes[index] == b'%' {
            if index + 2 >= bytes.len() { return Err(()); }
            let hex = std::str::from_utf8(&bytes[index + 1..index + 3]).map_err(|_| ())?;
            decoded.push(u8::from_str_radix(hex, 16).map_err(|_| ())?);
            index += 3;
        } else {
            decoded.push(bytes[index]);
            index += 1;
        }
    }
    let decoded = String::from_utf8(decoded).map_err(|_| ())?;
    if decoded.contains('\\') || decoded.chars().any(char::is_control) { return Err(()); }
    let trimmed = decoded.trim_start_matches('/');
    let path = Path::new(trimmed);
    if path.components().any(|part| !matches!(part, Component::Normal(_))) { return Err(()); }
    Ok(path.to_path_buf())
}

fn content_type(path: &Path) -> &'static str {
    match path.extension().and_then(|value| value.to_str()).unwrap_or("").to_ascii_lowercase().as_str() {
        "html" | "htm" => "text/html; charset=utf-8",
        "css" => "text/css; charset=utf-8",
        "js" | "mjs" => "text/javascript; charset=utf-8",
        "json" => "application/json; charset=utf-8",
        "svg" => "image/svg+xml",
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "gif" => "image/gif",
        "webp" => "image/webp",
        "ico" => "image/x-icon",
        "txt" => "text/plain; charset=utf-8",
        "xml" => "application/xml; charset=utf-8",
        "pdf" => "application/pdf",
        "wasm" => "application/wasm",
        _ => "application/octet-stream",
    }
}

fn write_response(
    stream: &mut TcpStream,
    status: &str,
    mime: &str,
    body: &[u8],
    head_only: bool,
) -> Result<(), String> {
    let header = format!(
        "HTTP/1.1 {status}\r\nContent-Type: {mime}\r\nContent-Length: {}\r\nX-Content-Type-Options: nosniff\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n",
        body.len()
    );
    stream.write_all(header.as_bytes()).map_err(|error| format!("response header failed: {error}"))?;
    if !head_only {
        stream.write_all(body).map_err(|error| format!("response body failed: {error}"))?;
    }
    stream.flush().map_err(|error| format!("response flush failed: {error}"))
}

#[cfg(test)]
mod tests {
    use super::decode_relative_path;
    use std::fs;


    #[test]
    fn dev_server_handler_serves_page_and_public_assets() {
        use std::{
            io::{Read, Write},
            net::{TcpListener, TcpStream},
            thread,
            time::{SystemTime, UNIX_EPOCH},
        };
        use crate::project::{self, Project};

        fn request(project: Project, fingerprint: String, target: &str) -> String {
            let listener = TcpListener::bind("127.0.0.1:0").unwrap();
            let address = listener.local_addr().unwrap();
            let target = target.to_owned();
            let server = thread::spawn(move || {
                let (mut stream, _) = listener.accept().unwrap();
                super::handle_request(&mut stream, &project, &fingerprint).unwrap();
            });
            let mut client = TcpStream::connect(address).unwrap();
            write!(client, "GET {target} HTTP/1.1\r\nHost: localhost\r\n\r\n").unwrap();
            let mut response = String::new();
            client.read_to_string(&mut response).unwrap();
            server.join().unwrap();
            response
        }

        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let root = std::env::temp_dir().join(format!("cs-dev-test-{}-{nonce}", std::process::id()));
        let root_text = root.to_string_lossy().to_string();
        project::init_project(&root_text).unwrap();
        let project = project::load_project(&root_text).unwrap();
        project::build_project(&project).unwrap();
        let fingerprint = project::fingerprint(&project).unwrap();

        let page = request(project.clone(), fingerprint.clone(), "/");
        assert!(page.starts_with("HTTP/1.1 200 OK"));
        assert!(page.contains("Bienvenido a CS"));
        assert!(page.contains("Edita src/main.cs"));
        assert!(page.contains("/__cs_reload"));

        let css = request(project.clone(), fingerprint.clone(), "/styles/site.css");
        assert!(css.starts_with("HTTP/1.1 200 OK"));
        assert!(css.contains("Content-Type: text/css; charset=utf-8"));
        assert!(css.contains("font-family: system-ui"));

        let missing = request(project, fingerprint, "/missing.js");
        assert!(missing.starts_with("HTTP/1.1 404 Not Found"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn request_paths_reject_traversal_and_accept_encoded_names() {
        assert!(decode_relative_path("/../secret").is_err());
        assert!(decode_relative_path("/%2e%2e/secret").is_err());
        assert!(decode_relative_path("/images/cs%20mark.svg").is_ok());
    }
}
