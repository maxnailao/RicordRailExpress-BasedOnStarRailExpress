package org.agmas.noellesroles.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * 雪原猎手「无线电雷达」实体 GeckoLib 渲染器。
 * <ul>
 *     <li>模型：{@code noellesroles:geo/entity/radio_radar.geo.json}</li>
 *     <li>动画：{@code noellesroles:animations/entity/radio_radar.animation.json}</li>
 *     <li>贴图：{@code noellesroles:textures/entity/radio_radar.png}</li>
 * </ul>
 */
public class RadioRadarEntityRenderer extends GeoEntityRenderer<RadioRadarEntity> {

    public RadioRadarEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(Noellesroles.id("radio_radar")));
        this.shadowRadius = 0.45F;
    }
}
