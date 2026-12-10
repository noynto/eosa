package me.noynto.eosa.application;

import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.video.VideoProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RemoveVideoFromJewelTest {

    final JewelId jewelId = new JewelId("j1");

    @Mock JewelProvider jewelProvider;
    @Mock VideoProvider videoProvider;

    @Test
    void handle_detachesTheVideoBeforeDeletingIt() {
        var jewel = new Jewel();
        jewel.setVideoId(new VideoId("v1"));
        when(jewelProvider.read(jewelId)).thenReturn(Optional.of(jewel));
        when(jewelProvider.write(jewel)).thenReturn(jewel);

        var result = handle().jewel();

        assertNull(result.getVideoId());
        InOrder order = inOrder(jewelProvider, videoProvider);
        order.verify(jewelProvider).write(jewel);
        order.verify(videoProvider).delete(new VideoId("v1"));
    }

    @Test
    void handle_changesNothingWhenThereIsNoVideo() {
        when(jewelProvider.read(jewelId)).thenReturn(Optional.of(new Jewel()));

        handle();

        verify(jewelProvider, never()).write(any());
        verify(videoProvider, never()).delete(any());
    }

    private RemoveVideoFromJewel.Result handle() {
        return new RemoveVideoFromJewel(jewelProvider, videoProvider).handle(new RemoveVideoFromJewel.Command(jewelId));
    }

}
