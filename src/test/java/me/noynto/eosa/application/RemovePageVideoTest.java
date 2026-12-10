package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.video.VideoProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RemovePageVideoTest {

    final PageVideoPlacement placement = PageVideoPlacement.WORKSHOPS;

    @Mock PageVideoProvider pageVideoProvider;
    @Mock VideoProvider videoProvider;

    @Test
    void handle_detachesTheVideoBeforeDeletingIt() {
        when(pageVideoProvider.read(placement)).thenReturn(Optional.of(new PageVideo(placement, new VideoId("v1"))));

        handle();

        InOrder order = inOrder(pageVideoProvider, videoProvider);
        order.verify(pageVideoProvider).delete(placement);
        order.verify(videoProvider).delete(new VideoId("v1"));
    }

    @Test
    void handle_changesNothingWhenThereIsNoVideo() {
        when(pageVideoProvider.read(placement)).thenReturn(Optional.empty());

        handle();

        verify(pageVideoProvider, never()).delete(any());
        verify(videoProvider, never()).delete(any());
    }

    private void handle() {
        new RemovePageVideo(pageVideoProvider, videoProvider).handle(new RemovePageVideo.Command(placement));
    }

}
