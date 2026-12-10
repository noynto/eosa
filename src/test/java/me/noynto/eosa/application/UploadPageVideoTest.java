package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.video.Mp4Samples;
import me.noynto.eosa.video.Video;
import me.noynto.eosa.video.VideoProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UploadPageVideoTest {

    @Mock PageVideoProvider pageVideoProvider;
    @Mock VideoProvider videoProvider;

    @Test
    void handle_savesTheNewVideoBeforeDeletingThePreviousOne() {
        var placement = PageVideoPlacement.WORKSHOPS;
        when(pageVideoProvider.read(placement)).thenReturn(Optional.of(new PageVideo(placement, new VideoId("old"))));
        var video = video("avc1");
        when(videoProvider.write(video)).thenAnswer(invocation -> {
            video.setId(new VideoId("new"));
            return video;
        });

        handle(video);

        InOrder order = inOrder(pageVideoProvider, videoProvider);
        order.verify(pageVideoProvider).write(new PageVideo(placement, new VideoId("new")));
        order.verify(videoProvider).delete(new VideoId("old"));
    }

    @Test
    void handle_refusesAVideoThatBrowsersCannotAllPlay() {
        assertThrows(UploadPageVideo.InvalidCommand.class, () -> handle(video("hvc1")));
        assertThrows(UploadPageVideo.InvalidCommand.class, () -> handle(null));
        verify(videoProvider, never()).write(any());
        verify(pageVideoProvider, never()).write(any());
    }

    private void handle(Video video) {
        new UploadPageVideo(pageVideoProvider, videoProvider)
                .handle(new UploadPageVideo.Command(PageVideoPlacement.WORKSHOPS, video));
    }

    private static Video video(String codec) {
        var video = new Video();
        video.setFormat("video/mp4");
        video.setContent(Mp4Samples.withVideoCodec(codec));
        return video;
    }

}
