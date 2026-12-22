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
#[derive(Clone, Debug, PartialEq)]
pub struct Settings {
    pub cfg: Config,
    pub version: Option<String>,
    pub scripts: bool,
    pub exclude: Vec<String>,
    dir: PathBuf,
}
impl Default for Settings {
    fn default() -> Self {
        Self {
            cfg: Config::default(),
            version: None,
            scripts: true,
            exclude: vec![],
            dir: PathBuf::new(),
        }
    }
}
fn rule_ids() -> impl Iterator<Item = &'static str> {
    RULES.iter().map(|&(id, _)| id).chain(["redundantPublic"])
}
impl Settings {
    pub fn read(path: &Path) -> Result<Self, String> {
        let file = path.display();
        let text = fs::read_to_string(path)
            .map_err(|e| format!("{file}: Cannot read the config file: {e}"))?;
        let settings = Self::parse(&text).map_err(|e| format!("{file}:{e}"))?;
        let version = env!("CARGO_PKG_VERSION");
        if let Some(required) = settings.version.as_deref().filter(|&v| v != version) {
            return Err(format!(
                "{file}: requires kotlinformat {required}, but this is kotlinformat {version}"
            ));
        }
        Ok(Self {
            dir: path.parent().unwrap_or(Path::new("")).into(),
            ..settings
        })
    }
    pub fn parse(text: &str) -> Result<Self, String> {
        let mut s = Self::default();
        let mut seen = HashSet::new();
        for (i, line) in text.lines().enumerate() {
            let line = line.trim();
            if line.is_empty() || line.starts_with('#') {
                continue;
            }
            let fail = |message: String| format!("{}: {message}", i + 1);
            let (k, v) = line
                .split_once('=')
                .map(|(k, v)| (k.trim(), v.trim()))
                .filter(|(k, v)| !k.is_empty() && !v.is_empty())
                .ok_or_else(|| fail(format!("Expected `option = value`, not `{line}`")))?;
            if !seen.insert(k) {
                return Err(fail(format!("`{k}` is set more than once")));
            }
            let boolean = || {
                v.parse::<bool>()
                    .map_err(|_| fail(format!("`{k}` must be `true` or `false`, not `{v}`")))
            };
            let number = || {
                v.parse::<i32>()
                    .ok()
                    .filter(|n| *n > 0)
                    .ok_or_else(|| fail(format!("`{k}` must be a positive number, not `{v}`")))
            };
            let list = || v.split(',').map(str::trim).filter(|x| !x.is_empty());
            match k {
                "version" => s.version = Some(v.into()),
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
                        _ => {
                            return Err(fail(format!(
                                "`{k}` must be one of LITERALS, NAMED_CALLS, EXPRESSIONS, not `{v}`"
                            )));
                        }
                    }
                }
                "disabledRules" => {
                    if let Some(x) = list().find(|&x| !rule_ids().any(|id| id == x)) {
                        let ids = rule_ids().collect::<Vec<_>>().join(", ");
                        return Err(fail(format!("Unknown rule `{x}`. The rules are {ids}")));
                    }
                    s.cfg.disabled = list().map(String::from).collect();
                    s.cfg.disabled.sort();
                    s.cfg.disabled.dedup()
                }
                "exclude" => {
                    for glob in list() {
                        let x = glob.trim_end_matches('/');
                        if x.is_empty() || x.starts_with('/') || x.contains('\\') {
                            return Err(fail(format!(
                                "`{k}` takes paths relative to this file that use `/`, not `{glob}`"
                            )));
                        }
                        s.exclude.push(x.into())
                    }
                }
                _ => return Err(fail(format!("Unknown option `{k}`"))),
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
            && !file.is_dir()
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
