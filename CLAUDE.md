# CodeHax

## Searching the code

This project is indexed by CodeGraph. For any search or lookup in the code (where something is,
how it works, who calls it, what a change affects), use CodeGraph first, before Grep, Glob or
reading files.

- MCP tool: `codegraph_explore` with `projectPath: "D:\\Projects\\CodeHax"`.
- Shell, if the tool is missing or fails: `codegraph explore "<symbols or question>"` (PowerShell;
  Git Bash does not have `codegraph` on PATH).

Name the symbols or files in the query. The source it returns counts as already read.

Fall back to Grep, Glob and Read for what the index does not cover: `content/` lesson data, string
resources, Markdown, Gradle scripts that return no results, and literal text searches.

Subagents do not see this by default, so put the same instruction in their prompts.
