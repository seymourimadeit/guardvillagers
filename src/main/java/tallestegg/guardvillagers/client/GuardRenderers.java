package tallestegg.guardvillagers.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import tallestegg.guardvillagers.GuardEntityType;
import tallestegg.guardvillagers.GuardVillagers;
import tallestegg.guardvillagers.client.renderer.GuardRenderer;
import tallestegg.guardvillagers.common.entities.Guard;

public class GuardRenderers {
    public static final DependentDeferredRegister.EntityRenderers ENTITY_RENDERERS = DependentDeferredRegister.createEntityRenderers(GuardVillagers.MODID);
    public static final DeferredHolder<EntityRendererProvider<?>, EntityRendererProvider<Guard>> GUARD_RENDERER = ENTITY_RENDERERS.registerRenderer(GuardEntityType.GUARD, GuardRenderer::new);
}
