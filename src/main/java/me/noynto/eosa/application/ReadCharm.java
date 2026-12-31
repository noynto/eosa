package me.noynto.eosa.application;

import me.noynto.eosa.charm.Charm;
import me.noynto.eosa.charm.CharmProvider;
import me.noynto.eosa.shared.CharmId;

public record ReadCharm(
        CharmProvider charmProvider
) {

    public Result handle(Command command) {
        return new Result(charmProvider.read(command.charmId())
                .orElseThrow(() -> new RuntimeException("La breloque " + command.charmId().value() + " n'existe pas.")));
    }

    public record Result(
            Charm charm
    ) {
    }

    public record Command(
            CharmId charmId
    ) {
    }

}
