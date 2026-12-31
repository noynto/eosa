package me.noynto.eosa.application;

import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.jewel.JewelState;
import me.noynto.eosa.shared.JewelId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReadJewelsTest {

    private final JewelProvider jewelProvider = mock(JewelProvider.class);

    private Jewel jewel(String id, JewelState state) {
        Jewel jewel = new Jewel();
        jewel.setId(new JewelId(id));
        jewel.setState(state);
        when(jewelProvider.read(jewel.getId())).thenReturn(Optional.of(jewel));
        return jewel;
    }

    @Test
    void keepsTheJewelsOfTheStateAndCountsAJewelWithoutStateAsADraft() {
        Jewel published = jewel("a", JewelState.PUBLISHED);
        Jewel draft = jewel("b", JewelState.DRAFTED);
        Jewel stateless = jewel("c", null);
        when(jewelProvider.readIds(Set.of(), Set.of()))
                .thenAnswer(call -> Stream.of(published.getId(), draft.getId(), stateless.getId()));
        var readJewels = new ReadJewels(jewelProvider);

        assertEquals(List.of(draft, stateless), readJewels.handle(new ReadJewels.Command(JewelState.DRAFTED)).jewels());
        assertEquals(List.of(published), readJewels.handle(new ReadJewels.Command(JewelState.PUBLISHED)).jewels());
    }
}
