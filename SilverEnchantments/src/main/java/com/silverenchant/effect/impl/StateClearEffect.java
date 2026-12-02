package com.silverenchant.effect.impl;

import com.silverenchant.effect.Args;
import com.silverenchant.effect.EffectContext;
import com.silverenchant.effect.EnchantEffect;
import com.silverenchant.state.Scope;
import com.silverenchant.state.StateArgs;

/**
 * 删除一条状态。死亡、退出、换世界时插件会自动清理，这个效果用于命中后的主动重置。
 */
public final class StateClearEffect implements EnchantEffect {

    @Override
    public String id() {
        return "state_clear";
    }

    @Override
    public void execute(EffectContext context, Args args) {
        String key = args.string("key", "").trim();
        if (key.isEmpty()) {
            context.warn("state_clear 缺少 key");
            return;
        }
        Scope scope = StateArgs.scope(args, context);
        boolean removed = context.clearState(scope, key);
        if (context.plugin().config().debug()) {
            context.debug("状态 " + scope.id() + "/" + key + (removed ? " 已清除" : " 本就不存在"));
        }
    }
}
