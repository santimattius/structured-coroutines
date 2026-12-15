package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType

internal class CompetingConsumeEachRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:competing-consume-each"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val scope = node.psi as? KtCallExpression ?: return
        val block = scope.explicitCoroutineScopeBlock() ?: return
        val owner = scope.parent as? KtNamedFunction ?: return
        if (owner.bodyExpression != scope) return
        val channels = owner.valueParameters.mapNotNull { parameter ->
            val type = parameter.typeReference ?: return@mapNotNull null
            if (type.typeElement is KtNullableType || !type.matchesWrittenName(type.typeElement.explicitName(), CHANNELS)) {
                return@mapNotNull null
            }
            parameter.name
        }.toSet()
        val seen = mutableSetOf<String>()
        for (statement in block.statements) {
            val child = statement as? KtCallExpression ?: continue
            if (!child.matchesCoroutineCallee("launch") || child.valueArgumentList?.arguments.orEmpty().isNotEmpty()) continue
            val childBody: KtBlockExpression = child.lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression
                ?: continue
            val expression = childBody.statements.singleOrNull() as? KtDotQualifiedExpression ?: continue
            val receiver = (expression.receiverExpression as? KtNameReferenceExpression)?.getReferencedName() ?: continue
            if (receiver !in channels || block.statements.filterIsInstance<KtNamedDeclaration>().any { it.name == receiver }) {
                continue
            }
            val consume = expression.selectorExpression as? KtCallExpression ?: continue
            if (!consume.matchesImportedSelector(CONSUME_EACH)) continue
            if (!seen.add(receiver)) {
                emit(expression.node.startOffset, "[CHANNEL_002] Do not use consumeEach from competing children on the same channel; iterate without owning cancellation.")
            }
        }
    }

    private companion object {
        val CHANNELS = setOf("kotlinx.coroutines.channels.ReceiveChannel", "kotlinx.coroutines.channels.Channel")
        val CONSUME_EACH = setOf("kotlinx.coroutines.channels.consumeEach")
    }
}
