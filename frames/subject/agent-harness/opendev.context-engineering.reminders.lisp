;;; subject: opendev-terminal-agent-2603 2.3.4 Context-Aware System Reminders: how short messages are injected just before the decision that would otherwise go wrong, so that early instructions keep their effect in a long run
;;; made-from: PapersAgentHarness_px_ef6086_oo01 / p-reminder-problem p-reminder-example p-reminder-cause p-reminder-approach p-event-detectors p-reminder-templates p-reminder-guards p-user-role-choice p-reminder-degradation p-reminder-evolution
;;; members: problem cause detectors
;;; moved into design-decision items: p-reminder-approach (short reminders just in time); p-reminder-templates (reminder text kept outside the code); p-reminder-guards (caps and one-shot flags); p-user-role-choice (reminders sent in the user role); p-reminder-degradation (the agent still works without reminders)
;;; children (:include / :frame, in the text's order): decisions (each item one copy of opendev.design-decision.lisp), changes (each item one copy of opendev.design-change.lisp)
;;; elsewhere: none
;;; left-out: the captions of Figures 11 and 12
(defrule reminders -> reminders-problem reminders-cause decisions reminders-detectors changes)
(defrule reminders-problem -> :instruction "長い実行で指示が効かなくなる問題を 1 文で書く" :sample "System reminders address a fundamental reliability problem in long-running agent sessions: as the conversation grows, the model’s attention drifts away from the initial system-prompt instructions, leading to silent failures such as premature task completion, abandoned error recovery, and unchecked exploration spirals (Figure 11).")
(defrule reminders-cause -> :instruction "その原因を指示文の位置から 1 文で書く" :sample "The root cause is simple: the system prompt sits at the very beginning of the conversation.")
(defrule decisions -> :instruction "催促の仕組みで下した設計の決定を、1 行に 1 つ決定の名前で挙げる。入れる時機、文面の置き場、回数の制限、入れる役割、欠けたときの動作のうち、このハーネスにあるもの" :frame "opendev.design-decision.lisp")
(defrule reminders-detectors -> :instruction "催促を入れる条件の数と種類を 1 文で書く" :sample "As shown in Figure 12, the injection layer monitors eight conditions at the boundary between tool execution and the next LLM call: tool failure without retry (with six error-specific recovery templates), exploration spirals (5+ consecutive reads), denied tool re-attempts, premature completion with incomplete todos, continued work after all todos are done, plan approval without follow-through, unprocessed subagent results, and empty completion messages.")
(defrule changes -> :instruction "催促の仕組みが経た転換を、1 行に 1 つ、置き換えた設計の名前で挙げる" :frame "opendev.design-change.lisp")
