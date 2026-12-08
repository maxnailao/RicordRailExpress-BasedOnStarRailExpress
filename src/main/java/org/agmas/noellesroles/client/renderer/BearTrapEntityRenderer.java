package org.agmas.noellesroles.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.BearTrapEntity;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * 捕兽夹实体渲染器。
 *
 * <p>资源约定（GeckoLib）：
 * <ul>
 *   <li>{@code noellesroles:geo/entity/bear_trap.geo.json}</li>
 *   <li>{@code noellesroles:animations/entity/bear_trap.animation.json}</li>
 *   <li>{@code noellesroles:textures/entity/bear_trap.png}</li>
 * </ul>
 */
public class BearTrapEntityRenderer extends GeoEntityRenderer<BearTrapEntity> {

    public BearTrapEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(Noellesroles.id("bear_trap")));
        this.shadowRadius = 0.5F;
    }
}
