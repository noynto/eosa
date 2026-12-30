package me.noynto.eosa.application;

import me.noynto.eosa.metal.MetalColor;
import me.noynto.eosa.metal.MetalColorProvider;
import me.noynto.eosa.shared.MetalColorId;

public record ReadMetalColor(
        MetalColorProvider metalColorProvider
) {

    public Result handle(Command command) {
        return new Result(metalColorProvider.read(command.metalColorId())
                .orElseThrow(() -> new RuntimeException("La couleur de métal " + command.metalColorId().value() + " n'existe pas.")));
    }

    public record Result(
            MetalColor metalColor
    ) {
    }

    public record Command(
            MetalColorId metalColorId
    ) {
    }

}
