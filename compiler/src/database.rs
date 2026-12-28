//! Embedded SQLite foundation for local-first CS projects.
//!
//! Database files are restricted to a caller-provided workspace. SQL values
//! are always bound as parameters; callers should never interpolate user data
//! into SQL strings.

use std::{
    fs,
    path::{Component, Path, PathBuf},
};

use rusqlite::{params_from_iter, types::Value as SqlValue, Connection, OptionalExtension};
use serde_json::{Map, Number, Value as JsonValue};

const MAX_PARAMETERS: usize = 999;
const MAX_ROWS: usize = 100_000;
const MAX_CELL_BYTES: usize = 5 * 1024 * 1024;

/// A connection to an embedded SQLite database inside a project workspace.
pub struct SqliteDatabase {
    connection: Connection,
    path: Option<PathBuf>,
}

impl std::fmt::Debug for SqliteDatabase {
    fn fmt(&self, formatter: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        formatter.debug_struct("SqliteDatabase").field("path", &self.path).finish_non_exhaustive()
    }
}

impl SqliteDatabase {
    /// Opens or creates a database file under `workspace`.
    ///
    /// The special path `:memory:` creates a temporary in-memory database.
    /// Absolute paths, parent traversal and symlinks are rejected.
    pub fn open(workspace: impl AsRef<Path>, path: impl AsRef<Path>) -> Result<Self, String> {
        let workspace = fs::canonicalize(workspace.as_ref())
            .map_err(|error| format!("cannot resolve database workspace: {error}"))?;
        if !workspace.is_dir() {
            return Err("database workspace must be a directory".into());
        }

        let requested = path.as_ref();
        if requested == Path::new(":memory:") {
            return Connection::open_in_memory()
                .map(|connection| Self { connection, path: None })
                .map_err(|error| format!("cannot open in-memory SQLite database: {error}"));
        }
        if requested.as_os_str().is_empty() || requested.is_absolute()
            || requested.components().any(|part| !matches!(part, Component::Normal(_)))
        {
            return Err("database path must be a relative path inside the CS workspace".into());
        }

        let mut current = workspace.clone();
        let components: Vec<_> = requested.components().collect();
        for (index, component) in components.iter().enumerate() {
            let Component::Normal(name) = component else {
                return Err("database path contains an unsafe component".into());
            };
            current.push(name);
            let is_file = index + 1 == components.len();
            match fs::symlink_metadata(&current) {
                Ok(metadata) if metadata.file_type().is_symlink() => {
                    return Err("database paths cannot traverse symbolic links".into());
                }
                Ok(metadata) if is_file && !metadata.is_file() => {
                    return Err("database path must point to a regular file".into());
                }
                Ok(metadata) if !is_file && !metadata.is_dir() => {
                    return Err("database parent path must be a directory".into());
                }
                Ok(_) => {}
                Err(error) if error.kind() == std::io::ErrorKind::NotFound => {
                    if is_file {
                        if let Some(parent) = current.parent() {
                            if !parent.is_dir() {
                                return Err("database parent directory does not exist".into());
                            }
                        }
                    } else {
                        return Err("database parent directory does not exist; create it first".into());
                    }
                }
                Err(error) => return Err(format!("cannot inspect database path: {error}")),
            }
        }

        let canonical_parent = current.parent()
            .ok_or_else(|| "database path has no parent directory".to_owned())?
            .canonicalize()
            .map_err(|error| format!("cannot resolve database parent: {error}"))?;
        if !canonical_parent.starts_with(&workspace) {
            return Err("database path escapes the CS workspace".into());
        }
        let file_name = current.file_name()
            .ok_or_else(|| "database path has no file name".to_owned())?;
        let safe_path = canonical_parent.join(file_name);
        let connection = Connection::open(&safe_path)
            .map_err(|error| format!("cannot open SQLite database: {error}"))?;
        connection.busy_timeout(std::time::Duration::from_secs(5))
            .map_err(|error| format!("cannot configure SQLite busy timeout: {error}"))?;
        Ok(Self { connection, path: Some(safe_path) })
    }

    /// Returns the database file path, or `None` for an in-memory database.
    pub fn path(&self) -> Option<&Path> {
        self.path.as_deref()
    }

    /// Executes a parameterized statement and returns the number of changed rows.
    pub fn execute(&mut self, sql: &str, parameters: &[JsonValue]) -> Result<usize, String> {
        let values = bind_values(parameters)?;
        self.connection.execute(sql, params_from_iter(values.iter()))
            .map_err(|error| format!("SQLite execute failed: {error}"))
    }

    /// Executes a batch of trusted SQL statements (for schema setup/migrations).
    ///
    /// This method does not accept parameters. Never interpolate untrusted data.
    pub fn execute_batch(&mut self, sql: &str) -> Result<(), String> {
        self.connection.execute_batch(sql)
            .map_err(|error| format!("SQLite batch failed: {error}"))
    }

    /// Runs a parameterized query and returns rows as JSON objects.
    pub fn query(&self, sql: &str, parameters: &[JsonValue]) -> Result<Vec<JsonValue>, String> {
        let values = bind_values(parameters)?;
        let mut statement = self.connection.prepare(sql)
            .map_err(|error| format!("SQLite prepare failed: {error}"))?;
        let column_names: Vec<String> = statement.column_names().iter().map(|name| (*name).to_owned()).collect();
        let mut rows = statement.query(params_from_iter(values.iter()))
            .map_err(|error| format!("SQLite query failed: {error}"))?;
        let mut output = Vec::new();
        while let Some(row) = rows.next().map_err(|error| format!("SQLite row read failed: {error}"))? {
            if output.len() >= MAX_ROWS {
                return Err(format!("SQLite query exceeds the {MAX_ROWS}-row result limit"));
            }
            let mut object = Map::new();
            for (index, name) in column_names.iter().enumerate() {
                let value = row.get::<_, SqlValue>(index)
                    .map_err(|error| format!("SQLite column read failed: {error}"))?;
                let value = json_value(value)?;
                if let JsonValue::String(text) = &value {
                    if text.len() > MAX_CELL_BYTES {
                        return Err("SQLite text cell exceeds the 5 MiB safety limit".into());
                    }
                }
                object.insert(name.clone(), value);
            }
            output.push(JsonValue::Object(object));
        }
        Ok(output)
    }

    /// Reads one optional scalar value from a parameterized query.
    pub fn query_scalar(&self, sql: &str, parameters: &[JsonValue]) -> Result<Option<JsonValue>, String> {
        let values = bind_values(parameters)?;
        self.connection.query_row(sql, params_from_iter(values.iter()), |row| row.get::<_, SqlValue>(0))
            .optional()
            .map_err(|error| format!("SQLite scalar query failed: {error}"))?
            .map(json_value)
            .transpose()
    }

    /// Begins a transaction. Use `commit` or `rollback` to finish it.
    pub fn begin(&mut self) -> Result<(), String> {
        self.execute_batch("BEGIN IMMEDIATE")
    }

    /// Commits the current transaction.
    pub fn commit(&mut self) -> Result<(), String> {
        self.execute_batch("COMMIT")
    }

    /// Rolls back the current transaction.
    pub fn rollback(&mut self) -> Result<(), String> {
        self.execute_batch("ROLLBACK")
    }
}

fn bind_values(parameters: &[JsonValue]) -> Result<Vec<SqlValue>, String> {
    if parameters.len() > MAX_PARAMETERS {
        return Err(format!("SQLite accepts at most {MAX_PARAMETERS} bound parameters per CS call"));
    }
    parameters.iter().map(|value| match value {
        JsonValue::Null => Ok(SqlValue::Null),
        JsonValue::Bool(value) => Ok(SqlValue::Integer(i64::from(*value))),
        JsonValue::Number(value) => {
            if let Some(integer) = value.as_i64() { Ok(SqlValue::Integer(integer)) }
            else if let Some(decimal) = value.as_f64() { Ok(SqlValue::Real(decimal)) }
            else { Err("SQLite parameter number is outside the supported range".into()) }
        }
        JsonValue::String(value) => Ok(SqlValue::Text(value.clone())),
        JsonValue::Array(_) | JsonValue::Object(_) => Err("SQLite parameters must be scalar JSON values; encode collections as JSON text".into()),
    }).collect()
}

fn json_value(value: SqlValue) -> Result<JsonValue, String> {
    match value {
        SqlValue::Null => Ok(JsonValue::Null),
        SqlValue::Integer(value) => Ok(JsonValue::Number(Number::from(value))),
        SqlValue::Real(value) => Number::from_f64(value).map(JsonValue::Number)
            .ok_or_else(|| "SQLite returned a non-finite number".into()),
        SqlValue::Text(value) => Ok(JsonValue::String(value)),
        SqlValue::Blob(_) => Err("SQLite BLOB results are not supported by the initial JSON database API".into()),
    }
}

#[cfg(test)]
mod tests {
    use super::SqliteDatabase;
    use serde_json::json;
    use std::{fs, time::{SystemTime, UNIX_EPOCH}};

    fn workspace() -> std::path::PathBuf {
        let id = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let path = std::env::temp_dir().join(format!("cs-sqlite-test-{id}"));
        fs::create_dir_all(&path).unwrap();
        path
    }

    #[test]
    fn creates_database_and_uses_parameterized_values() {
        let root = workspace();
        let mut db = SqliteDatabase::open(&root, "app.db").unwrap();
        db.execute_batch("CREATE TABLE users (id INTEGER PRIMARY KEY, name TEXT NOT NULL, active INTEGER NOT NULL)").unwrap();
        assert_eq!(db.execute("INSERT INTO users (name, active) VALUES (?1, ?2)", &[json!("Ada"), json!(true)]).unwrap(), 1);
        let rows = db.query("SELECT id, name, active FROM users WHERE name = ?1", &[json!("Ada' OR 1=1 --")]).unwrap();
        assert!(rows.is_empty());
        let rows = db.query("SELECT id, name, active FROM users WHERE name = ?1", &[json!("Ada")]).unwrap();
        assert_eq!(rows, vec![json!({"id":1,"name":"Ada","active":1})]);
        drop(db);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn transaction_can_commit_and_rollback() {
        let root = workspace();
        let mut db = SqliteDatabase::open(&root, ":memory:").unwrap();
        db.execute_batch("CREATE TABLE counts (value INTEGER)").unwrap();
        db.begin().unwrap();
        db.execute("INSERT INTO counts VALUES (?1)", &[json!(1)]).unwrap();
        db.rollback().unwrap();
        assert_eq!(db.query_scalar("SELECT COUNT(*) FROM counts", &[]).unwrap(), Some(json!(0)));
        db.begin().unwrap();
        db.execute("INSERT INTO counts VALUES (?1)", &[json!(2)]).unwrap();
        db.commit().unwrap();
        assert_eq!(db.query_scalar("SELECT value FROM counts", &[]).unwrap(), Some(json!(2)));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_absolute_and_parent_traversal_paths() {
        let root = workspace();
        assert!(SqliteDatabase::open(&root, "../escape.db").is_err());
        assert!(SqliteDatabase::open(&root, "/tmp/escape.db").is_err());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_non_scalar_parameters_and_caps_parameter_count() {
        let root = workspace();
        let mut db = SqliteDatabase::open(&root, ":memory:").unwrap();
        assert!(db.execute("SELECT 1", &[json!({"nested":true})]).is_err());
        assert!(db.execute("SELECT 1", &vec![json!(1); 1000]).is_err());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn persistent_file_reopens_with_existing_data() {
        let root = workspace();
        {
            let mut db = SqliteDatabase::open(&root, "persist.db").unwrap();
            db.execute_batch("CREATE TABLE state (value TEXT)").unwrap();
            db.execute("INSERT INTO state VALUES (?1)", &[json!("saved")]).unwrap();
        }
        let db = SqliteDatabase::open(&root, "persist.db").unwrap();
        assert_eq!(db.query_scalar("SELECT value FROM state", &[]).unwrap(), Some(json!("saved")));
        drop(db);
        fs::remove_dir_all(root).unwrap();
    }
}
