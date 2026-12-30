package tallestegg.guardvillagers;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import tallestegg.guardvillagers.client.GuardRenderers;

@Mod(value = GuardVillagers.MODID, dist = Dist.CLIENT)
public class GuardVillagersClient {
    public GuardVillagersClient(ModContainer container, IEventBus modEventBus) {
        GuardRenderers.ENTITY_RENDERERS.register(modEventBus);
    }
}
