mod accessors;
mod braces;
mod classes;
mod functions;
mod imports;
mod literals;
mod modifiers;
mod operators;
mod parentheses;
mod query;
mod semicolons;
mod types;

use crate::{builder::Config, tree::T};
use accessors::{accessor_type, redundant_accessor};
use braces::{else_braces, loop_braces, when_braces};
use classes::{constructor_keyword, empty_class_body, empty_primary_constructor};
use functions::{expression_body, redundant_return, redundant_unit};
use imports::{sort_imports, unused_imports};
use literals::{number_case, template_braces};
use modifiers::{modifier_order, redundant_public};
use operators::{negated_operators, null_comparison};
use parentheses::{
    clarifying_parentheses, empty_annotation_parentheses, empty_call_parentheses,
    redundant_parentheses,
};
pub use query::unlabeled;
use semicolons::semicolons;
use types::{any_bound, redundant_type};

#[derive(Debug, Clone, PartialEq)]
pub struct Edit {
    pub start: usize,
    pub end: usize,
    pub rep: String,
}

fn e(start: usize, end: usize, rep: impl Into<String>) -> Edit {
    Edit {
        start,
        end,
        rep: rep.into(),
    }
}

type Out = Vec<Edit>;

pub fn apply(text: &str, edits: &mut Out) -> String {
    edits.sort_by_key(|x| (x.start, x.end));
    for w in edits.windows(2) {
        assert!(
            w[0].end <= w[1].start,
            "overlapping edits {:?} {:?}",
            w[0],
            w[1]
        )
    }
    let mut s = String::with_capacity(text.len() + 64);
    let mut p = 0;
    for x in edits.iter() {
        s.push_str(&text[p..x.start]);
        s.push_str(&x.rep);
        p = x.end
    }
    s.push_str(&text[p..]);
    s
}

pub type RuleFn = fn(T, &Config, &mut Out);
pub const RULES: [(&str, RuleFn); 26] = [
    ("redundantSemicolons", semicolons),
    ("expressionBody", expression_body),
    ("redundantType", redundant_type),
    ("emptyClassBody", empty_class_body),
    ("sortImports", sort_imports),
    ("clarifyingParentheses", clarifying_parentheses),
    ("redundantWhenBraces", when_braces),
    ("loopBraces", loop_braces),
    ("redundantTemplateBraces", template_braces),
    ("modifierOrder", modifier_order),
    ("redundantUnit", redundant_unit),
    ("emptyCallParentheses", empty_call_parentheses),
    ("redundantConstructorKeyword", constructor_keyword),
    ("emptyPrimaryConstructor", empty_primary_constructor),
    ("redundantReturn", redundant_return),
    ("unusedImports", unused_imports),
    ("negatedOperators", negated_operators),
    ("nullComparisonOrder", null_comparison),
    ("redundantElseBraces", else_braces),
    ("redundantParentheses", redundant_parentheses),
    ("redundantAccessorType", accessor_type),
    ("redundantAccessor", redundant_accessor),
    ("redundantAnyBound", any_bound),
    ("emptyAnnotationParentheses", empty_annotation_parentheses),
    ("numberLiteralCase", number_case),
    ("redundantPublic", redundant_public),
];
