package example.silverbridge;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/** Optional integration example. Do not bundle SilverEnchantments inside this JAR. */
public final class OptionalBridge extends JavaPlugin {
    private static final String SIGNAL = "silverenchantmentsoptionalbridgeexample:signal";
    private Runnable releaseSignal;
    private java.util.function.Predicate<org.bukkit.entity.Player> signal;

    @Override public void onEnable() {
        var dependency = getServer().getPluginManager().getPlugin("SilverEnchantments");
        if (dependency != null && dependency.isEnabled()) ApiAccess.register(this);
    }

    @Override public void onDisable() {
        if (releaseSignal != null) releaseSignal.run();
        releaseSignal = null;
        signal = null;
    }
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        var dependency = getServer().getPluginManager().getPlugin("SilverEnchantments");
        if (dependency == null || !dependency.isEnabled()) {
            sender.sendMessage("SilverEnchantments not active; optional integration skipped.");
            return true;
        }
        if (args.length == 1 && args[0].equals("signal")) {
            if (sender instanceof org.bukkit.entity.Player player && signal != null) {
                sender.sendMessage(signal.test(player) ? "Signal offered to main hand." : "Signal unavailable.");
            } else {
                sender.sendMessage("Signal requires a logged-in player and the registered bridge.");
            }
            return true;
        }
        sender.sendMessage(ApiAccess.summary() + "; signal registered=" + (signal != null));
        return true;
    }

    // Only link the optional API after the server confirms the dependency is enabled.
    private static final class ApiAccess {
        private static void register(OptionalBridge owner) {
            if (!com.silverenchant.api.SilverEnchantsAPI.isAvailable()) return;
            var registration = com.silverenchant.api.SilverEnchantsAPI.registerTrigger(owner, SIGNAL);
            owner.signal = registration::fire;
            owner.releaseSignal = registration::close;
        }

        private static String summary() {
            if (!com.silverenchant.api.SilverEnchantsAPI.isAvailable()) {
                return "SilverEnchantments API not ready; optional integration skipped.";
            }
            return "SilverEnchantments active: " + com.silverenchant.api.SilverEnchantsAPI.getEnchants().size()
                    + " definitions; life_steal present="
                    + com.silverenchant.api.SilverEnchantsAPI.getEnchant("life_steal").isPresent();
        }
    }
}
