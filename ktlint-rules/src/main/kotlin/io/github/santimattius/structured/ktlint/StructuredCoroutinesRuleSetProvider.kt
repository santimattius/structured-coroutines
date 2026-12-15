package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.cli.ruleset.core.api.RuleSetV2Provider
import io.github.ktlint.core.rule.engine.core.api.RuleSetId
import io.github.ktlint.core.rule.engine.core.api.RuleV2Provider

internal const val RULE_SET_ID = "structured-coroutines"

class StructuredCoroutinesRuleSetProvider : RuleSetV2Provider(RuleSetId(RULE_SET_ID)) {
    override fun getRuleProviders(): Set<RuleV2Provider> = setOf(
        RuleV2Provider { GlobalScopeUsageRule() },
        RuleV2Provider { DispatchersUnconfinedRule() },
        RuleV2Provider { JobInBuilderContextRule() },
        RuleV2Provider { RedundantLaunchInCoroutineScopeRule() },
        RuleV2Provider { RunBlockingInSuspendRule() },
        RuleV2Provider { SequentialAsyncAwaitRule() },
        RuleV2Provider { DiscardedAsyncRule() },
        RuleV2Provider { CancellationExceptionSubclassRule() },
        RuleV2Provider { PublicMutableFlowRule() },
        RuleV2Provider { RunBlockingInsteadOfRunTestRule() },
        RuleV2Provider { InlineCoroutineScopeRule() },
        RuleV2Provider { UnstructuredLaunchInRule() },
        RuleV2Provider { EmptyCancellationCatchRule() },
        RuleV2Provider { SynchronizedInSuspendRule() },
        RuleV2Provider { RedundantWithContextRule() },
        RuleV2Provider { SuspendCleanupRule() },
        RuleV2Provider { BlockingCallInFlowRule() },
        RuleV2Provider { BlockingFutureGetRule() },
        RuleV2Provider { EagerStateInRule() },
        RuleV2Provider { NonCooperativeLoopRule() },
        RuleV2Provider { ReuseCancelledScopeRule() },
        RuleV2Provider { MisplacedCoroutineCatchRule() },
        RuleV2Provider { CompetingConsumeEachRule() },
        RuleV2Provider { RememberedScopeInitRule() },
        RuleV2Provider { DirectComposableSideEffectRule() },
        RuleV2Provider { DirectLifecycleCollectionRule() },
        RuleV2Provider { AndroidCollectAsStateRule() },
        RuleV2Provider { BlockingOnWrongDispatcherRule() },
        RuleV2Provider { RealDelayInTestRule() },
        RuleV2Provider { OpenCallbackFlowRule() },
        RuleV2Provider { FreshChannelDrainRule() },
        RuleV2Provider { SiblingDispatchersRaceRule() },
        RuleV2Provider { SideEffectInFlowMapRule() },
    )
}
