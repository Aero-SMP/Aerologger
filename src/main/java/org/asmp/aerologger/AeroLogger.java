package org.asmp.aerologger;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.event.BlockEventListener;
import org.asmp.aerologger.event.CommandListener;
import org.asmp.aerologger.event.PlayerEventListener;
import org.asmp.aerologger.util.ContainerTracker;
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
        NeoForge.EVENT_BUS.register(new ContainerTracker());
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        DebugLogger.log("ServerStartingEvent received!");
        DatabaseManager.init(event.getServer().getServerDirectory().toFile());
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        DebugLogger.log("ServerStoppingEvent received!");
        DatabaseManager.shutdown();
    }
}