use crate::{
    builder::{Config, Inference},
    rules::RULES,
};
use std::{
    collections::{HashMap, HashSet},
    fs,
    path::{Path, PathBuf},
    sync::Arc,
};
pub struct Settings {
    pub cfg: Config,
    dir: PathBuf,
    exclude: Vec<String>,
    scripts: bool,
}
impl Default for Settings {
    fn default() -> Self {
        Self {
            cfg: Config::default(),
            dir: PathBuf::new(),
            exclude: vec![],
            scripts: true,
        }
    }
}
impl Settings {
    pub fn read(path: &Path) -> Result<Self, String> {
        let mut s = Settings {
            dir: path.parent().unwrap_or(Path::new("")).into(),
            ..Default::default()
        };
        let content = fs::read_to_string(path).map_err(|e| format!("{}: {e}", path.display()))?;
        let mut seen = HashSet::new();
        for (i, line) in content.lines().enumerate() {
            let line = line.trim();
            if line.is_empty() || line.starts_with('#') {
                continue;
            }
            let fail = |msg: &str| format!("{}:{}: {msg}: {line}", path.display(), i + 1);
            let (k, v) = line
                .split_once('=')
                .ok_or_else(|| fail("expected option = value"))?;
            let k = k.trim();
            let v = v.trim();
            if k.is_empty() || v.is_empty() {
                return Err(fail("expected option = value"));
            }
            if !seen.insert(k) {
                return Err(fail("duplicate option"));
            }
            let boolean = || {
                v.parse::<bool>()
                    .map_err(|_| fail("expected true or false"))
            };
            let number = || {
                v.parse::<i32>()
                    .ok()
                    .filter(|n| *n > 0)
                    .ok_or_else(|| fail("expected a positive number"))
            };
            let list = || v.split(',').map(str::trim).filter(|x| !x.is_empty());
            match k {
                "version" => {
                    if v != env!("CARGO_PKG_VERSION") {
                        return Err(fail("formatter version mismatch"));
                    }
                }
                "formatScripts" => s.scripts = boolean()?,
                "maxLineLength" => s.cfg.max = number()?,
                "indent" => s.cfg.indent = number()?,
                "continuationIndent" => s.cfg.cont = number()?,
                "explicitApi" => s.cfg.explicit_api = boolean()?,
                "namedArgumentsOnSeparateLines" => s.cfg.named_lines = boolean()?,
                "spaceAroundRanges" => s.cfg.range_spaces = boolean()?,
                "trailingCommas" => s.cfg.trailing_commas = boolean()?,
                "typeInference" => {
                    s.cfg.inference = match v {
                        "LITERALS" => Inference::Literals,
                        "NAMED_CALLS" => Inference::NamedCalls,
                        "EXPRESSIONS" => Inference::Expressions,
                        _ => return Err(fail("unknown type inference mode")),
                    }
                }
                "disabledRules" => {
                    for x in list() {
                        if x != "redundantPublic" && !RULES.iter().any(|&(id, _)| id == x) {
                            return Err(fail("unknown rule"));
                        }
                        s.cfg.disabled.push(x.into())
                    }
                }
                "exclude" => {
                    for x in list() {
                        let x = x.trim_end_matches('/');
                        if x.is_empty() || x.starts_with('/') || x.contains('\\') {
                            return Err(fail("invalid relative path"));
                        }
                        s.exclude.push(x.into())
                    }
                }
                _ => return Err(fail("unknown option")),
            }
        }
        Ok(s)
    }
    pub fn includes(&self, path: &Path) -> bool {
        if !self.scripts && path.extension().is_some_and(|x| x == "kts") {
            return false;
        }
        if self.exclude.is_empty() {
            return true;
        }
        let rel = path
            .strip_prefix(&self.dir)
            .unwrap_or(path)
            .to_string_lossy()
            .replace(std::path::MAIN_SEPARATOR, "/");
        !self.exclude.iter().any(|g| glob(g, &rel))
    }
}
fn glob(pattern: &str, path: &str) -> bool {
    let s: Vec<_> = path.chars().collect();
    let mut active = vec![false; s.len() + 1];
    active[0] = true;
    let mut chars = pattern.chars().peekable();
    while let Some(c) = chars.next() {
        if c == '*' {
            let cross = chars.next_if_eq(&'*').is_some();
            if cross && chars.next_if_eq(&'/').is_some() {
                let mut found = false;
                for (i, &ch) in s.iter().enumerate() {
                    found |= active[i];
                    if found && ch == '/' {
                        active[i + 1] = true
                    }
                }
            } else {
                for (i, &ch) in s.iter().enumerate() {
                    active[i + 1] |= active[i] && (cross || ch != '/')
                }
            }
        } else {
            for (i, &ch) in s.iter().enumerate().rev() {
                active[i + 1] = active[i] && (c == ch || c == '?' && ch != '/')
            }
            active[0] = false
        }
    }
    active[s.len()] || s.iter().enumerate().any(|(i, &c)| c == '/' && active[i])
}
#[derive(Default)]
pub struct Lookup(HashMap<PathBuf, Arc<Settings>>);
impl Lookup {
    pub fn find(&mut self, dir: &Path) -> Result<Arc<Settings>, String> {
        if let Some(s) = self.0.get(dir) {
            return Ok(s.clone());
        }
        let file = dir.join(".kotlinformat");
        let s = if file
            .try_exists()
            .map_err(|e| format!("{}: {e}", file.display()))?
        {
            Arc::new(Settings::read(&file)?)
        } else if let Some(p) = dir.parent()
            && !dir.join(".git").exists()
        {
            self.find(p)?
        } else {
            Arc::default()
        };
        self.0.insert(dir.into(), s.clone());
        Ok(s)
    }
}
