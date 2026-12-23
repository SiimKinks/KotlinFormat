#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Inference {
    Literals,
    NamedCalls,
    Expressions,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Config {
    pub inference: Inference,
    pub explicit_api: bool,
    pub disabled: Vec<String>,
    pub max: i32,
    pub indent: i32,
    pub cont: i32,
    pub named_lines: bool,
    pub trailing_commas: bool,
    pub range_spaces: bool,
}

impl Default for Config {
    fn default() -> Self {
        Config {
            inference: Inference::NamedCalls,
            explicit_api: true,
            disabled: vec![],
            max: 120,
            indent: 2,
            cont: 4,
            named_lines: true,
            trailing_commas: false,
            range_spaces: true,
        }
    }
}
