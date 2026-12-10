package me.noynto.eosa.application;

import me.noynto.eosa.image.Image;
import me.noynto.eosa.image.ImageProvider;
import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.ImageId;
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
    @Mock ImageProvider imageProvider;

    @Test
    void handle_savesTheNewVideoBeforeDeletingThePreviousOne() {
        var placement = PageVideoPlacement.WORKSHOPS;
        when(pageVideoProvider.read(placement)).thenReturn(Optional.of(new PageVideo(placement, new VideoId("old"), null)));
        var video = video("avc1");
        when(videoProvider.write(video)).thenAnswer(invocation -> {
            video.setId(new VideoId("new"));
            return video;
        });

        handle(video);

        InOrder order = inOrder(pageVideoProvider, videoProvider);
        order.verify(pageVideoProvider).write(new PageVideo(placement, new VideoId("new"), null));
        order.verify(videoProvider).delete(new VideoId("old"));
    }

    @Test
    void handle_refusesAVideoThatBrowsersCannotAllPlay() {
        assertThrows(UploadPageVideo.InvalidCommand.class, () -> handle(video("hvc1")));
        assertThrows(UploadPageVideo.InvalidCommand.class, () -> handle(null));
        verify(videoProvider, never()).write(any());
        verify(pageVideoProvider, never()).write(any());
    }

    @Test
    void handle_requiresAPosterWithTheFirstHomeVideo() {
        when(pageVideoProvider.read(PageVideoPlacement.HOME_MAKING)).thenReturn(Optional.empty());

        assertThrows(UploadPageVideo.InvalidCommand.class,
                () -> handle(PageVideoPlacement.HOME_MAKING, video("avc1"), null));
        assertThrows(UploadPageVideo.InvalidCommand.class,
                () -> handle(PageVideoPlacement.HOME_MAKING, null, poster()));
        verify(videoProvider, never()).write(any());
        verify(imageProvider, never()).upload(any());
    }

    @Test
    void handle_replacesOnlyThePosterWhenOnlyThePosterIsSent() {
        var placement = PageVideoPlacement.HOME_MAKING;
        when(pageVideoProvider.read(placement))
                .thenReturn(Optional.of(new PageVideo(placement, new VideoId("v"), new ImageId("old"))));
        var poster = poster();
        when(imageProvider.upload(poster)).thenAnswer(invocation -> {
            poster.setId(new ImageId("new"));
            return poster;
        });

        handle(placement, null, poster);

        verify(pageVideoProvider).write(new PageVideo(placement, new VideoId("v"), new ImageId("new")));
        verify(imageProvider).delete(new ImageId("old"));
        verify(videoProvider, never()).delete(any());
    }

    @Test
    void handle_refusesAPosterWhereThePhotoOfThePageIsUsed() {
        assertThrows(UploadPageVideo.InvalidCommand.class,
                () -> handle(PageVideoPlacement.STORY, video("avc1"), poster()));
        verify(videoProvider, never()).write(any());
    }

    private void handle(PageVideoPlacement placement, Video video, Image poster) {
        new UploadPageVideo(pageVideoProvider, videoProvider, imageProvider)
                .handle(new UploadPageVideo.Command(placement, video, poster));
    }

    private static Image poster() {
        var image = new Image();
        image.setFormat("image/webp");
        return image;
    }

    private void handle(Video video) {
        new UploadPageVideo(pageVideoProvider, videoProvider, imageProvider)
                .handle(new UploadPageVideo.Command(PageVideoPlacement.WORKSHOPS, video, null));
    }

    private static Video video(String codec) {
        var video = new Video();
        video.setFormat("video/mp4");
        video.setContent(Mp4Samples.withVideoCodec(codec));
        return video;
    }

}
