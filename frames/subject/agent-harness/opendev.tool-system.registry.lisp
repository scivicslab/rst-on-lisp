;;; subject: opendev-terminal-agent-2603 2.4.1 Registry Architecture and Schema Construction: how tools are grouped behind one registry that builds their schemas and dispatches calls, and the design decisions about categories, hooks and approval
;;; made-from: PapersAgentHarness_px_4b87f6_oo01 / p-three-components p-schema-builder p-tool-registry
;;; members: components schema dispatch
;;; moved into design-decision items: p-registry-need and p-registry-evolution (handler categories instead of a flat namespace), p-tool-lifecycle-hooks (lifecycle hooks), p-approval-gate (approval gate with autonomy levels and fixed danger rules), p-approval-persistence (persistence and precedence of approval rules)
;;; children (:include / :frame, in the text's order): decisions (each item one copy of opendev.design-decision.lisp)
;;; elsewhere: the approval paragraphs belong, in a tree of the whole harness, to permissions; they stay in the decision items here because the paper explains them inside this node
;;; left-out: the caption of Figure 16
(defrule registry -> registry-components registry-schema registry-dispatch decisions)
(defrule registry-components -> :instruction "道具の仕組みを分ける関心を 1 文で書く" :sample "The tool system separates schema construction, dispatch routing, and lifecycle hooks into distinct components.")
(defrule registry-schema -> :instruction "道具の定義を集める部品と、集める出どころを 1 文で書く" :sample "ToolSchemaBuilder assembles JSON schemas from three sources: (1) static _BUILTIN_TOOL_SCHEMAS defining approximately 40 built-in tools, with descriptions loaded from markdown templates via load_tool_description(); (2) dynamically discovered MCP schemas, including only those tools in the _discovered_mcp_tools set to avoid context bloat; and (3) subagent schemas injected by the SubAgentManager when present.")
(defrule registry-dispatch -> :instruction "呼び出しを取り扱い部品へ配る部品を 1 文で書く" :sample "ToolRegistry serves as the central dispatcher, mapping tool names to handler methods across 12 handler classes organized by category (file, process, web, notebook, user interaction, task management, thinking, MCP discovery, batch execution; see Table 1 in Appendix A for the complete mapping).")
(defrule decisions -> :instruction "道具の仕組みで下した設計の決定を、1 行に 1 つ決定の名前で挙げる。道具の分類、拡張のためのフック、承認の門、消せない危険の規則、承認の規則の保存のうち、このハーネスにあるもの" :frame "opendev.design-decision.lisp")
