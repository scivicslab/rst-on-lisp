Turing Workflow runs workflows written in YAML. A workflow is a state machine: it starts in state "0", and each
step names a state it leaves and a state it enters, and the actions to run on the way. An action is a call to a
named actor: `actor: <name>`, `method: <action name>`, `arguments: ...`. A step succeeds when all its actions
succeed; when one fails, the interpreter tries the next step that leaves the same state. A workflow ends in state
"end". Every action answers an action result: whether it succeeded, and a message (text) that the next action can
read as `${result}`.

An actor is an object the workflow can name. Built-in actors are always there (`loader`, `log`, `vars`, `calc`,
`list`, `str`, `out`, `interpreter`, `this`). A plugin is a jar that adds actors: a workflow loads it with
`loader.loadJar` and makes an actor of one of its classes with `loader.createChild` under a name of its choosing, and
from then on calls that actor's actions by that name. In a plugin, the work is done by a plain Java class (it knows
nothing of workflows and can be called directly from Java), and a second class gives that object its actions: it
turns the action name and the argument text into a call of the plain class and the call's outcome into an action
result. Actions of one actor run one at a time, in the order they were called, so an actor's own state needs no lock;
several actors run at the same time.

The workflows run on an operator's machine and may reach other machines over SSH (plugin-ssh, plugin-inventory),
call a local LLM through the GPU broker (an HTTP service that queues chat and embedding requests to several GPU
servers and serves interactive callers before background work), record what they did in an H2 database
(plugin-log-db), read secrets from Vault (plugin-vault, plugin-secret), search papers (plugin-arxiv,
plugin-openalex, plugin-semantic-scholar) or the web (plugin-web), and write reports (plugin-report). The plugin
rst-frame turns books (markdown files of OCR'd pages) into a database of how people explain things: a book's table
of contents, its sections, the rule files of rst-on-lisp (a section's sentences and how they relate, in the terms of
Rhetorical Structure Theory), the smallest units of explanation (consecutive blocks explaining one main concept along
one axis: a sequence, a structure or a set), and for each unit its causes and motives, its relations to other
concepts, its properties (what it is, has and does) and the similar concepts in other books.
