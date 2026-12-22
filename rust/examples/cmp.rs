// cmp <input dir> <expected dir> [width]: formats every input with the whole pipeline and compares with the expected file.
use kotlinformat::builder::Config;
use std::{
    fs,
    path::{Path, PathBuf},
};
fn walk(d: &Path, o: &mut Vec<PathBuf>) {
    for e in fs::read_dir(d).unwrap() {
        let p = e.unwrap().path();
        if p.is_symlink() {
            continue;
        } else if p.is_dir() {
            walk(&p, o)
        } else if p.extension().is_some_and(|x| x == "kt" || x == "kts") {
            o.push(p)
        }
    }
}
fn main() {
    let a: Vec<String> = std::env::args().collect();
    let mut f = vec![];
    walk(Path::new(&a[1]), &mut f);
    f.sort();
    let cfg = Config {
        max: a.get(3).map_or(120, |x| x.parse().unwrap()),
        ..Default::default()
    };
    let (mut bad, mut shown, mut err) = (0, 0, 0);
    let mut bump = bumpalo::Bump::new();
    for p in &f {
        let rel = p.strip_prefix(&a[1]).unwrap();
        let s = fs::read_to_string(p).unwrap();
        let want = fs::read_to_string(Path::new(&a[2]).join(rel)).unwrap();
        let r = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            kotlinformat::format::format(&s, p.extension().unwrap() == "kts", &cfg, &mut bump)
        }));
        match r {
            Err(_) => {
                bad += 1;
                err += 1;
                println!("PANIC {}", rel.display())
            }
            Ok(Err(m)) => {
                bad += 1;
                err += 1;
                println!(
                    "ERROR {}: {}",
                    rel.display(),
                    m.to_string().chars().take(300).collect::<String>()
                )
            }
            Ok(Ok(o)) if o != want => {
                bad += 1;
                if shown < 25 {
                    shown += 1;
                    let (x, y): (Vec<_>, Vec<_>) = (want.lines().collect(), o.lines().collect());
                    let i = x.iter().zip(&y).take_while(|(a, b)| a == b).count();
                    println!("--- {}:{}", rel.display(), i + 1);
                    for l in x.iter().skip(i.saturating_sub(1)).take(4) {
                        println!("  want {l}")
                    }
                    for l in y.iter().skip(i.saturating_sub(1)).take(4) {
                        println!("  got  {l}")
                    }
                }
            }
            _ => {}
        }
    }
    println!("{} files, {bad} differ ({err} errors)", f.len());
    if bad != 0 || f.is_empty() {
        std::process::exit(1)
    }
}
