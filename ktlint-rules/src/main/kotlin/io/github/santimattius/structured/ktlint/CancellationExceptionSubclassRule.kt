package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CLASS
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtClass

internal class CancellationExceptionSubclassRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:cancellation-exception-subclass"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CLASS) return
        val klass = node.psi as? KtClass ?: return
        if (klass.name == null || klass.isInterface()) return
        if (klass.superTypeListEntries.any { entry ->
                entry.matchesWrittenName(entry.typeReference?.typeElement.explicitName(), CANCELLATION_TYPES)
            }
        ) {
            emit(node.startOffset, "[EXCEPT_002] Do not extend CancellationException for domain errors.")
        }
    }

    private companion object {
        val CANCELLATION_TYPES = setOf(
            "kotlin.coroutines.cancellation.CancellationException",
            "kotlinx.coroutines.CancellationException",
            "java.util.concurrent.CancellationException",
        )
    }
}
