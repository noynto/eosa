package me.noynto.eosa.application;

import java.util.List;
import java.util.Set;
import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.jewel.JewelState;

/** Les bijoux d'un état, pour les listes de l'administration. Un bijou sans état est un brouillon. */
public record ReadJewels(
        JewelProvider jewelProvider
) {

    public Result handle(Command command) {
        return new Result(jewelProvider.readIds(Set.of(), Set.of())
                .map(id -> jewelProvider.read(id).orElseThrow())
                .filter(jewel -> (jewel.getState() == null ? JewelState.DRAFTED : jewel.getState()) == command.state())
                .toList());
    }

    public record Result(
            List<Jewel> jewels
    ) {
    }

    public record Command(
            JewelState state
    ) {
    }

}
