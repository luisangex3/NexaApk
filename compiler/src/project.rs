use std::{
    collections::hash_map::DefaultHasher,
    fs,
    hash::{Hash, Hasher},
    path::{Component, Path, PathBuf},
};

use crate::{module_loader, runtime};

#[derive(Clone, Debug)]
pub struct Project {
    pub name: String,
    pub version: String,
    pub description: String,
    pub root: PathBuf,
    pub entry: PathBuf,
    pub output: PathBuf,
    pub public: PathBuf,
    pub port: u16,
}

fn safe_relative(value: &str, label: &str) -> Result<PathBuf, String> {
    let path = Path::new(value);
    if value.trim().is_empty() || path.is_absolute() ||
        path.components().any(|part| !matches!(part, Component::Normal(_))) {
        return Err(format!("project setting '{label}' must be a safe relative path"));
    }
    Ok(path.to_path_buf())
}

fn valid_project_version(version: &str) -> bool {
    let parts = version.split('.').collect::<Vec<_>>();
    parts.len() == 3 && parts.iter().all(|part| {
        !part.is_empty()
            && part.bytes().all(|byte| byte.is_ascii_digit())
            && (part == &"0" || !part.starts_with('0'))
            && part.parse::<u64>().is_ok()
    })
}

fn read_config(root: &Path) -> Result<(String, String, String, String, String, String, u16), String> {
    let config_path = root.join("cs.toml");
    let source = fs::read_to_string(&config_path)
        .map_err(|error| format!("cannot read {}: {error}", config_path.display()))?;
    let mut section = String::new();
    let mut name = root.file_name().and_then(|v| v.to_str()).unwrap_or("cs-project").to_owned();
    let mut version = "0.1.0".to_owned();
    let mut description = String::new();
    let mut entry = "src/main.cs".to_owned();
    let mut output = "dist".to_owned();
    let mut public = "public".to_owned();
    let mut port = 3000_u16;

    for (index, raw) in source.lines().enumerate() {
        let line = raw.split('#').next().unwrap_or("").trim();
        if line.is_empty() { continue; }
        if line.starts_with('[') && line.ends_with(']') {
            section = line[1..line.len() - 1].trim().to_owned();
            if section != "project" {
                return Err(format!("{}:{}: only [project] is supported", config_path.display(), index + 1));
            }
            continue;
        }
        if section != "project" {
            return Err(format!("{}:{}: settings must be inside [project]", config_path.display(), index + 1));
        }
        let (key, raw_value) = line.split_once('=')
            .ok_or_else(|| format!("{}:{}: expected key = value", config_path.display(), index + 1))?;
        let key = key.trim();
        let value = raw_value.trim();
        let string_value = || -> Result<String, String> {
            if value.len() < 2 || !value.starts_with('"') || !value.ends_with('"') {
                return Err(format!("{}:{}: '{key}' must be a quoted string", config_path.display(), index + 1));
            }
            Ok(value[1..value.len() - 1].to_owned())
        };
        match key {
            "name" => name = string_value()?,
            "version" => {
                version = string_value()?;
                if !valid_project_version(&version) {
                    return Err(format!("{}:{}: version must use MAJOR.MINOR.PATCH (for example 1.2.3)", config_path.display(), index + 1));
                }
            }
            "description" => description = string_value()?,
            "entry" => entry = string_value()?,
            "output" => output = string_value()?,
            "public" => public = string_value()?,
            "port" => {
                port = value.parse::<u16>().map_err(|_| {
                    format!("{}:{}: port must be an integer from 1 to 65535", config_path.display(), index + 1)
                })?;
                if port == 0 { return Err("project port must be between 1 and 65535".into()); }
            }
            _ => return Err(format!("{}:{}: unknown project setting '{key}'", config_path.display(), index + 1)),
        }
    }
    Ok((name, version, description, entry, output, public, port))
}

pub fn load_project(path: &str) -> Result<Project, String> {
    let root = fs::canonicalize(path)
        .map_err(|error| format!("cannot open project folder '{path}': {error}"))?;
    if !root.is_dir() { return Err(format!("'{path}' is not a project directory")); }
    let (name, version, description, entry_value, output_value, public_value, port) = read_config(&root)?;
    if name.trim().is_empty() { return Err("project name cannot be empty".into()); }

    let entry_rel = safe_relative(&entry_value, "entry")?;
    let output_rel = safe_relative(&output_value, "output")?;
    let public_rel = safe_relative(&public_value, "public")?;
    if output_rel == public_rel || output_rel.starts_with(&public_rel) || public_rel.starts_with(&output_rel) {
        return Err("project output and public folders must not overlap".into());
    }
    if let Some(source_dir) = entry_rel.parent() {
        if output_rel == source_dir || output_rel.starts_with(source_dir) {
            return Err("project output cannot be inside the source folder".into());
        }
    }

    let entry = root.join(&entry_rel);
    let entry_real = fs::canonicalize(&entry)
        .map_err(|error| format!("cannot read entry file '{}': {error}", entry.display()))?;
    if !entry_real.starts_with(&root) || !entry_real.is_file() {
        return Err("project entry file must be inside the project folder".into());
    }
    let output = root.join(&output_rel);
    let public = root.join(&public_rel);
    Ok(Project { name, version, description, root, entry, output, public, port })
}

fn copy_directory(source: &Path, destination: &Path) -> Result<(), String> {
    if !source.exists() { return Ok(()); }
    let metadata = fs::symlink_metadata(source)
        .map_err(|error| format!("cannot inspect public folder: {error}"))?;
    if metadata.file_type().is_symlink() {
        return Err("public folder cannot be a symbolic link".into());
    }
    if !metadata.is_dir() { return Err("public path must be a directory".into()); }

    for item in fs::read_dir(source).map_err(|error| format!("cannot read public folder: {error}"))? {
        let item = item.map_err(|error| format!("cannot read public entry: {error}"))?;
        let source_path = item.path();
        let item_type = item.file_type().map_err(|error| format!("cannot inspect public entry: {error}"))?;
        if item_type.is_symlink() {
            return Err(format!("symbolic links are not supported in public assets: {}", source_path.display()));
        }
        let target = destination.join(item.file_name());
        if item_type.is_dir() {
            fs::create_dir_all(&target).map_err(|error| format!("cannot create asset folder: {error}"))?;
            copy_directory(&source_path, &target)?;
        } else if item_type.is_file() {
            if let Some(parent) = target.parent() {
                fs::create_dir_all(parent).map_err(|error| format!("cannot create asset folder: {error}"))?;
            }
            fs::copy(&source_path, &target)
                .map_err(|error| format!("cannot copy asset '{}': {error}", source_path.display()))?;
        }
    }
    Ok(())
}

pub fn build_project(project: &Project) -> Result<PathBuf, String> {
    let entry_real = fs::canonicalize(&project.entry)
        .map_err(|error| format!("cannot read entry file: {error}"))?;
    if !entry_real.starts_with(&project.root) {
        return Err("project entry file resolves outside the project folder".into());
    }
    let source_root = project.entry.parent()
        .ok_or_else(|| "project entry has no source folder".to_owned())?;
    let program = module_loader::load_within(&entry_real, source_root)
        .map_err(|error| format!("{}: {error}", project.entry.display()))?;
    let html = runtime::build_web(&program)
        .map_err(|error| format!("{}: {error}", project.entry.display()))?;

    if let Some(parent) = project.output.parent() {
        fs::create_dir_all(parent).map_err(|error| format!("cannot create output parent: {error}"))?;
        let canonical_parent = fs::canonicalize(parent)
            .map_err(|error| format!("cannot resolve output parent: {error}"))?;
        if !canonical_parent.starts_with(&project.root) {
            return Err("project output resolves outside the project folder".into());
        }
    }
    if project.output.exists() {
        let metadata = fs::symlink_metadata(&project.output)
            .map_err(|error| format!("cannot inspect output folder: {error}"))?;
        if metadata.file_type().is_symlink() || !metadata.is_dir() {
            return Err("project output must be a normal directory, not a file or symbolic link".into());
        }
        let canonical_output = fs::canonicalize(&project.output)
            .map_err(|error| format!("cannot resolve output folder: {error}"))?;
        if !canonical_output.starts_with(&project.root) || canonical_output == project.root {
            return Err("project output resolves outside the project folder".into());
        }
        fs::remove_dir_all(&project.output)
            .map_err(|error| format!("cannot clean output folder: {error}"))?;
    }
    fs::create_dir_all(&project.output)
        .map_err(|error| format!("cannot create output folder: {error}"))?;
    copy_directory(&project.public, &project.output)?;
    let index = project.output.join("index.html");
    fs::write(&index, html).map_err(|error| format!("cannot write '{}': {error}", index.display()))?;
    Ok(index)
}

pub fn fingerprint(project: &Project) -> Result<String, String> {
    let mut files = vec![project.root.join("cs.toml"), project.entry.clone()];
    if let Some(source_folder) = project.entry.parent() {
        if source_folder.exists() {
            let mut source_files = Vec::new();
            collect_files(source_folder, &mut source_files)?;
            files.extend(source_files.into_iter().filter(|path| {
                path.extension().and_then(|value| value.to_str()) == Some("cs")
            }));
        }
    }
    if project.public.exists() {
        collect_files(&project.public, &mut files)?;
    }
    files.sort();
    files.dedup();
    let mut hasher = DefaultHasher::new();
    for path in files {
        let relative = path.strip_prefix(&project.root).unwrap_or(&path);
        relative.to_string_lossy().hash(&mut hasher);
        match fs::read(&path) {
            Ok(bytes) => bytes.hash(&mut hasher),
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => 0_u8.hash(&mut hasher),
            Err(error) => return Err(format!("cannot fingerprint '{}': {error}", path.display())),
        }
    }
    Ok(format!("{:016x}", hasher.finish()))
}

fn collect_files(path: &Path, files: &mut Vec<PathBuf>) -> Result<(), String> {
    let metadata = fs::symlink_metadata(path)
        .map_err(|error| format!("cannot inspect '{}': {error}", path.display()))?;
    if metadata.file_type().is_symlink() {
        return Err(format!("symbolic links are not supported in public assets: {}", path.display()));
    }
    if metadata.is_file() {
        files.push(path.to_path_buf());
    } else if metadata.is_dir() {
        let mut entries = fs::read_dir(path)
            .map_err(|error| format!("cannot read '{}': {error}", path.display()))?
            .map(|entry| entry.map(|entry| entry.path()))
            .collect::<Result<Vec<_>, _>>()
            .map_err(|error| format!("cannot read directory entry: {error}"))?;
        entries.sort();
        for entry in entries { collect_files(&entry, files)?; }
    }
    Ok(())
}

pub fn init_project(path: &str) -> Result<(), String> {
    let root = PathBuf::from(path);
    if root.exists() {
        if !root.is_dir() { return Err(format!("'{path}' already exists and is not a directory")); }
        if root.join("cs.toml").exists() { return Err(format!("'{path}' already contains a CS project")); }
    }
    fs::create_dir_all(root.join("src")).map_err(|error| format!("cannot create source folder: {error}"))?;
    fs::create_dir_all(root.join("public/styles")).map_err(|error| format!("cannot create styles folder: {error}"))?;
    fs::create_dir_all(root.join("public/images")).map_err(|error| format!("cannot create images folder: {error}"))?;

    let name = root.file_name().and_then(|value| value.to_str()).unwrap_or("my-cs-site");
    let config = format!(
        "[project]\nname = \"{}\"\nversion = \"0.1.0\"\ndescription = \"A CS project\"\nentry = \"src/main.cs\"\noutput = \"dist\"\npublic = \"public\"\nport = 3000\n",
        name.replace('"', "")
    );
    let source = r#"# Your first CS Web project.
fijo title = "Mi sitio con CS"

dato content = main(
    stylesheet("/styles/site.css") +
    header(classed("section", "hero",
        h1("Bienvenido a CS") +
        p("Edita src/main.cs y mira cómo cambia tu sitio.")
    )) +
    section(
        h2("Tu primera página") +
        p("CS construye HTML, estilos y archivos estáticos.") +
        img("/images/cs-mark.svg", "Marca de CS")
    ) +
    footer(p("Creado con CS"))
)

mostrar page(title, content)
"#;
    let css = r#"body {
    margin: 0;
    color: #242233;
    background: #f6f5fa;
    font-family: system-ui, sans-serif;
}
main { max-width: 860px; margin: 0 auto; padding: 40px 20px; }
.hero { padding: 32px; border-radius: 18px; color: white; background: #30264d; }
img { max-width: 100%; height: auto; }
footer { margin-top: 40px; color: #777; }
"#;
    let image = r##"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 160 80" role="img" aria-label="CS">
<rect width="160" height="80" rx="16" fill="#30264d"/>
<text x="80" y="54" font-family="system-ui,sans-serif" font-size="42" font-weight="700" text-anchor="middle" fill="white">CS</text>
</svg>
"##;
    fs::write(root.join("cs.toml"), config).map_err(|error| format!("cannot write cs.toml: {error}"))?;
    fs::write(root.join("src/main.cs"), source).map_err(|error| format!("cannot write main.cs: {error}"))?;
    fs::write(root.join("public/styles/site.css"), css).map_err(|error| format!("cannot write site.css: {error}"))?;
    fs::write(root.join("public/images/cs-mark.svg"), image).map_err(|error| format!("cannot write cs-mark.svg: {error}"))?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn temp_project_path() -> PathBuf {
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        std::env::temp_dir().join(format!("cs-project-test-{}-{nonce}", std::process::id()))
    }

    #[test]
    fn project_versions_reject_leading_zeroes_and_overflow() {
        assert!(!valid_project_version("01.2.3"));
        assert!(!valid_project_version("1.2.18446744073709551616"));
        assert!(valid_project_version("0.0.1"));
        assert!(valid_project_version("12.34.56"));
    }

    #[test]
    fn project_metadata_is_loaded_and_versions_are_validated() {
        let path = temp_project_path();
        let path_text = path.to_string_lossy().to_string();
        init_project(&path_text).unwrap();
        let config_path = path.join("cs.toml");
        let config = fs::read_to_string(&config_path).unwrap()
            .replace("version = \"0.1.0\"", "version = \"2.4.1\"")
            .replace("description = \"A CS project\"", "description = \"Reusable game tools\"");
        fs::write(&config_path, config).unwrap();
        let project = load_project(&path_text).unwrap();
        assert_eq!(project.version, "2.4.1");
        assert_eq!(project.description, "Reusable game tools");

        let invalid = fs::read_to_string(&config_path).unwrap().replace("2.4.1", "2.4");
        fs::write(&config_path, invalid).unwrap();
        assert!(load_project(&path_text).unwrap_err().contains("MAJOR.MINOR.PATCH"));
        fs::remove_dir_all(path).unwrap();
    }

    #[test]
    fn new_project_builds_html_and_copies_static_assets() {
        let path = temp_project_path();
        let path_text = path.to_string_lossy().to_string();
        init_project(&path_text).unwrap();
        let project = load_project(&path_text).unwrap();
        let index = build_project(&project).unwrap();
        assert!(index.exists());
        assert_eq!(project.name, path.file_name().unwrap().to_string_lossy());
        assert_eq!(project.version, "0.1.0");
        assert_eq!(project.description, "A CS project");
        assert!(project.output.join("styles/site.css").exists());
        assert!(project.output.join("images/cs-mark.svg").exists());
        let html = fs::read_to_string(index).unwrap();
        assert!(html.contains("<link rel=\"stylesheet\""));
        assert!(html.contains("/images/cs-mark.svg"));
        let source = fs::read_to_string(path.join("src/main.cs")).unwrap();
        assert!(source.contains("fijo title"));
        assert!(source.contains("mostrar page(title, content)"));
        assert!(source.contains("h1(\"Bienvenido a CS\")"));
        fs::remove_dir_all(path).unwrap();
    }
}
