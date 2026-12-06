package org.asmp.aerologger;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.event.BlockEventListener;
import org.asmp.aerologger.event.CommandListener;
import org.asmp.aerologger.event.PlayerEventListener;
import org.asmp.aerologger.util.DebugLogger;

@Mod(AeroLogger.MODID)
public class AeroLogger {
    public static final String MODID = "aerologger";

    public AeroLogger(IEventBus modEventBus) {
        DebugLogger.log("AeroLogger Mod Constructor triggered.");
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(new CommandListener());
        NeoForge.EVENT_BUS.register(new BlockEventListener());
        NeoForge.EVENT_BUS.register(new PlayerEventListener());
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        DebugLogger.log("ServerStartingEvent received!");
        DatabaseManager.init(event.getServer().getServerDirectory().toFile(), event.getServer().registryAccess());
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        DebugLogger.log("ServerStoppedEvent received!");
        DatabaseManager.shutdown();
    }
}