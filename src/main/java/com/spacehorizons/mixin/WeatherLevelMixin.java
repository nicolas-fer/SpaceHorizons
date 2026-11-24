package com.spacehorizons.mixin;

import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.atmosphere.AtmosphereModel;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sem chuva nem neve onde não há atmosfera. O vanilla só consulta {@code canHaveWeather} na lógica (isRaining), mas o desenho da chuva
 * ({@code WeatherEffectRenderer.extractRenderState}), as partículas e o som ({@code ClientLevel.tickWeatherEffects}), o céu e a neblina
 * ({@code WeatherAttributes}) leem {@code getRainLevel} direto: o {@code /weather rain} (ou o clima que o servidor manda) chovia no
 * estaleiro e no espaço, que herdam o relógio de clima do overworld. Zerar o nível aqui corta tudo de uma vez; o trovão é
 * {@code thunderLevel * rainLevel}, então cai junto.
 */
@Mixin(Level.class)
abstract class WeatherLevelMixin {
    @Inject(method = "getRainLevel(F)F", at = @At("RETURN"), cancellable = true)
    private void spacehorizons$noRainWithoutAtmosphere(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (cir.getReturnValueF() > 0.0F && spacehorizons$noAtmosphere((Level) (Object) this)) {
            cir.setReturnValue(0.0F);
        }
    }

    /** Dimensão de espaço, estaleiro, ou corpo com atmosfera ausente (Lua, Mercúrio, luas de Júpiter, Ceres); Terra, Marte e Vênus ficam como estão. */
    private static boolean spacehorizons$noAtmosphere(Level level) {
        if (SpaceDimension.is(level) || ShipYard.is(level)) {
            return true;
        }
        return Planets.forLevel(level).map(planet -> !AtmosphereModel.of(planet).present()).orElse(false);
    }
}
