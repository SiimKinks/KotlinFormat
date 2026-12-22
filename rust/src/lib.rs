#![allow(clippy::too_many_arguments, clippy::type_complexity)]
pub mod builder;
pub mod call;
pub mod comment;
pub mod config;
pub mod decl;
pub mod doc;
pub mod equiv;
pub mod flow;
pub mod format;
pub mod kdoc;
mod lexer;
pub mod op;
mod parser;
pub mod printer;
pub mod rules;
pub mod strings;
mod syntax;
pub mod tree;
