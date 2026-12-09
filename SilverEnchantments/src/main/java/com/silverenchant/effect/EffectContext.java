package com.silverenchant.effect;

import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.SilverEnchantments;
import com.silverenchant.effect.chain.ChainContext;
import com.silverenchant.effect.chain.ExecutionChain;
import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.state.Scope;
import com.silverenchant.state.StateKey;
import com.silverenchant.targeting.TargetResolver;
import com.silverenchant.targeting.TargetSpec;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * 效果执行上下文：把「谁、用哪件物品、什么附魔、多少级、触发了什么事件」打包在一起。
 */
public final class EffectContext {

    private final SilverEnchantments plugin;
    private final Player player;
    private final LivingEntity victim;
    private final LivingEntity attacker;
    private final ItemStack item;
    private final EnchantDefinition enchant;
    private final int level;
    private final Trigger trigger;
    private final String triggerId;
    private final Event event;
    private final ExecutionChain chain;
    private final Map<String, Double> locals;

    /**
     * 兼容旧构造：没有显式链路时自建一条根链（预算与深度取默认值）。
     * 插件内部统一走带 {@link ExecutionChain} 的重载，以共享同一条链的预算。
     */
    public EffectContext(SilverEnchantments plugin, Player player, LivingEntity victim, ItemStack item,
                         EnchantDefinition enchant, int level, Trigger trigger, Event event) {
        this(plugin, player, victim, item, enchant, level, trigger, event,
                ExecutionChain.root(ExecutionChain.DEFAULT_MAX_DEPTH, ExecutionChain.DEFAULT_BUDGET), null);
    }

    public EffectContext(SilverEnchantments plugin, Player player, LivingEntity victim, ItemStack item,
                         EnchantDefinition enchant, int level, Trigger trigger, Event event,
                         ExecutionChain chain) {
        this(plugin, player, victim, item, enchant, level, trigger, event, chain, null);
    }

    /**
     * @param attacker 造成这次事件的实体（受击时是攻击者；近战/击杀时与 {@code player} 相同），
     *                 供 {@code target: attacker} 使用，可为 {@code null}
     */
    public EffectContext(SilverEnchantments plugin, Player player, LivingEntity victim, ItemStack item,
                         EnchantDefinition enchant, int level, Trigger trigger, Event event,
                         ExecutionChain chain, LivingEntity attacker) {
        this(plugin, player, victim, item, enchant, level, trigger, event, chain, attacker, Map.of());
    }

    /** Create a continuation with an independent copy of the captured local values. */
    public EffectContext(SilverEnchantments plugin, Player player, LivingEntity victim, ItemStack item,
                         EnchantDefinition enchant, int level, Trigger trigger, Event event,
                         ExecutionChain chain, LivingEntity attacker, Map<String, Double> localSnapshot) {
        this(plugin, player, victim, item, enchant, level, trigger, trigger == null ? null : trigger.id(),
                event, chain, attacker, localSnapshot);
    }

    public EffectContext(SilverEnchantments plugin, Player player, LivingEntity victim, ItemStack item,
                         EnchantDefinition enchant, int level, Trigger trigger, String triggerId, Event event,
                         ExecutionChain chain, LivingEntity attacker, Map<String, Double> localSnapshot) {
        this.plugin = plugin;
        this.triggerId = triggerId;
        this.player = player;
        this.victim = victim;
        this.attacker = attacker;
        this.item = item;
        this.enchant = enchant;
        this.level = level;
        this.trigger = trigger;
        this.event = event;
        this.chain = chain;
        this.locals = new HashMap<>();
        localSnapshot.forEach(this::setLocal);
    }

    public void setLocal(String name, double value) {
        if (name == null || name.isEmpty() || !Double.isFinite(value)) {
            throw new IllegalArgumentException("Local name must be nonempty and value finite");
        }
        locals.put(name, value);
    }

    /** Returns null for a local that has not been assigned. */
    public Double local(String name) {
        return locals.get(name);
    }

    /** Immutable snapshot, suitable for capturing when scheduling a continuation. */
    public Map<String, Double> localSnapshot() {
        return Map.copyOf(locals);
    }

    public SilverEnchantments plugin() {
        return plugin;
    }

    public Player player() {
        return player;
    }

    public LivingEntity victim() {
        return victim;
    }

    /** 造成这次事件的实体；受击类触发器里是攻击者，近战/击杀里就是玩家本人。 */
    public LivingEntity attacker() {
        return attacker;
    }

    public ItemStack item() {
        return item;
    }

    public EnchantDefinition enchant() {
        return enchant;
    }

    public int level() {
        return level;
    }

    public String triggerId() { return triggerId; }

    /** The built-in trigger, or null for an explicitly registered external trigger. */
    public Trigger trigger() {
        return trigger;
    }

    public Event event() {
        return event;
    }

    /** 当前执行链节点。 */
    public ExecutionChain chain() {
        return chain;
    }

    /**
     * 本次触发是否由附魔自己造成（链深度 &gt; 0）。
     * 效果/条件可以据此区分「玩家真的打了一下」和「附魔的二次伤害」。
     */
    public boolean derived() {
        return chain.depth() > 0;
    }

    /**
     * 附魔造成的伤害。会自动登记为当前链的衍生事件，
     * 由子链路继续处理，深度超限时直接放弃这次伤害。
     */
    public void damage(LivingEntity target, double amount) {
        if (target == null || target.isDead() || amount <= 0) {
            return;
        }
        ExecutionChain child = chain.derive(enchant.id() + "@" + trigger.id() + ":damage");
        if (child == null) {
            debug("衍生伤害被链路上限拦截（depth=" + chain.depth() + "/" + chain.maxDepth() + "）");
            return;
        }
        try (ChainContext.Scope ignored = ChainContext.derivedScope(child)) {
            target.damage(amount, player);
        }
    }

    /**
     * 在派生作用域里执行一段可能间接造成伤害的逻辑（例如瞬间伤害药水）。
     *
     * @return {@code false} 表示链路深度已到上限，本次效果被拦下
     */
    public boolean runAsDerived(String cause, Runnable action) {
        ExecutionChain child = chain.derive(enchant.id() + "@" + trigger.id() + ":" + cause);
        if (child == null) {
            debug("效果 " + cause + " 被链路上限拦截（depth=" + chain.depth() + "/" + chain.maxDepth() + "）");
            return false;
        }
        try (ChainContext.Scope ignored = ChainContext.derivedScope(child)) {
            action.run();
        }
        return true;
    }

    /**
     * 召唤闪电。{@code real = true} 时会产生真实伤害，因此同样登记为衍生事件；
     * 深度超限时降级为纯视觉效果，不阻断主流程。
     */
    public LightningStrike strikeLightning(boolean real) {
        Location location = location();
        if (!real) {
            return world().strikeLightningEffect(location);
        }
        ExecutionChain child = chain.derive(enchant.id() + "@" + trigger.id() + ":lightning");
        if (child == null) {
            debug("真实闪电被链路上限拦截，降级为视觉效果（depth=" + chain.depth() + "）");
            return world().strikeLightningEffect(location);
        }
        try (ChainContext.Scope ignored = ChainContext.derivedScope(child)) {
            return world().strikeLightning(location);
        }
    }

    public Map<String, Double> variables() {
        return enchant.variables(level);
    }

    public double evaluate(String expression) {
        return enchant.evaluate(expression, level);
    }

    public double random() {
        return RandomSource.nextDouble();
    }

    public boolean chance(double probability) {
        if (probability <= 0) {
            return false;
        }
        return probability >= 1 || random() < probability;
    }

    // ------------------------------------------------------------------
    // 伤害操作
    // ------------------------------------------------------------------

    public EntityDamageEvent damageEvent() {
        return event instanceof EntityDamageEvent damage ? damage : null;
    }

    public double damage() {
        EntityDamageEvent damage = damageEvent();
        return damage == null ? 0 : damage.getDamage();
    }

    public double finalDamage() {
        EntityDamageEvent damage = damageEvent();
        return damage == null ? 0 : damage.getFinalDamage();
    }

    public void setDamage(double value) {
        EntityDamageEvent damage = damageEvent();
        if (damage != null) {
            damage.setDamage(Math.max(0, value));
        }
    }

    public void multiplyDamage(double factor) {
        setDamage(damage() * Math.max(0, factor));
    }

    public void addDamage(double amount) {
        setDamage(damage() + amount);
    }

    public void reduceDamage(double amount) {
        setDamage(Math.max(0, damage() - Math.max(0, amount)));
    }

    public void cancelDamage() {
        setDamage(0);
    }

    // ------------------------------------------------------------------
    // 状态与冷却
    // ------------------------------------------------------------------

    /** 当前服务端 tick；状态过期都按它计算。 */
    public long tick() {
        return plugin.states().now();
    }

    public StateKey stateKey(Scope scope, String name) {
        return plugin.states().keyOf(this, scope, name);
    }

    public double state(Scope scope, String name) {
        return plugin.states().value(this, scope, name);
    }

    /**
     * 累加状态值。
     *
     * @param cap 大于 0 时是上限
     * @param ttl 持续时间（tick），&lt;= 0 表示永不过期（TARGET / PAIR 会补默认时长）
     * @return 写入后的数值
     */
    public double addState(Scope scope, String name, double delta, double cap, long ttl) {
        return plugin.states().add(this, scope, name, delta, cap, ttl);
    }

    public double setState(Scope scope, String name, double value, long ttl) {
        return plugin.states().set(this, scope, name, value, ttl);
    }

    public boolean clearState(Scope scope, String name) {
        return plugin.states().clear(this, scope, name);
    }

    /**
     * 尝试占用一次冷却。
     *
     * @return {@code false} 表示仍在冷却中，调用方应跳过这次效果
     */
    public boolean cooldown(Scope scope, String name, long ticks) {
        return plugin.states().tryCooldown(this, scope, name, ticks);
    }

    public long cooldownRemaining(Scope scope, String name) {
        return plugin.states().remaining(this, scope, name);
    }

    // ------------------------------------------------------------------
    // 目标选择
    // ------------------------------------------------------------------

    /**
     * 按配置解析本次效果要作用的实体。
     *
     * <p>返回空列表是正常结果（目标已消失、过滤后没人），调用方直接跳过即可。</p>
     */
    public List<LivingEntity> targets(TargetSpec spec) {
        return TargetResolver.resolve(this, spec);
    }

    /** 只取第一个目标，没有时返回 {@code null}。 */
    public LivingEntity target(TargetSpec spec) {
        List<LivingEntity> resolved = targets(spec);
        return resolved.isEmpty() ? null : resolved.get(0);
    }

    // ------------------------------------------------------------------
    // 其他辅助
    // ------------------------------------------------------------------

    public void heal(double amount) {
        heal(player, amount);
    }

    public void heal(LivingEntity target, double amount) {
        if (target == null || amount <= 0 || target.isDead()) {
            return;
        }
        AttributeInstance attribute = target.getAttribute(Attribute.MAX_HEALTH);
        double maxHealth = attribute == null ? 20.0 : attribute.getValue();
        target.setHealth(Math.min(maxHealth, target.getHealth() + amount));
    }

    public World world() {
        return player.getWorld();
    }

    public Location location() {
        return victim != null ? victim.getLocation() : player.getLocation();
    }

    public void warn(String message) {
        plugin.getLogger().warning("[" + enchant.id() + "/" + trigger.id() + "] " + message);
    }

    public void debug(String message) {
        if (plugin.config().debug()) {
            plugin.getLogger().info("[" + enchant.id() + "/" + trigger.id() + "] " + message);
        }
    }
}
