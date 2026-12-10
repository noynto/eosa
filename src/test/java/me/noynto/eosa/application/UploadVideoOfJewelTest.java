package me.noynto.eosa.application;

import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.shared.JewelId;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UploadVideoOfJewelTest {

    final JewelId jewelId = new JewelId("j1");

    @Mock JewelProvider jewelProvider;
    @Mock VideoProvider videoProvider;

    @Test
    void handle_storesTheVideoThenDeletesThePreviousOne() {
        var jewel = new Jewel();
        jewel.setVideoId(new VideoId("old"));
        when(jewelProvider.read(jewelId)).thenReturn(Optional.of(jewel));
        var video = video(Mp4Samples.withVideoCodec("avc1"));
        when(videoProvider.write(video)).thenAnswer(invocation -> {
            video.setId(new VideoId("new"));
            return video;
        });
        when(jewelProvider.write(jewel)).thenReturn(jewel);

        var result = handle(video).jewel();

        assertEquals(new VideoId("new"), result.getVideoId());
        InOrder order = inOrder(jewelProvider, videoProvider);
        order.verify(jewelProvider).write(jewel);
        order.verify(videoProvider).delete(new VideoId("old"));
    }

    @Test
    void handle_refusesAVideoThatBrowsersCannotAllPlay() {
        assertThrows(UploadVideoOfJewel.InvalidCommand.class, () -> handle(video(Mp4Samples.withVideoCodec("hvc1"))));
        assertThrows(UploadVideoOfJewel.InvalidCommand.class, () -> handle(video(new byte[0])));
        assertThrows(UploadVideoOfJewel.InvalidCommand.class, () -> handle(video(new byte[Video.MAX_SIZE + 1])));
        assertThrows(UploadVideoOfJewel.InvalidCommand.class, () -> handle(null));
        verify(videoProvider, never()).write(any());
        verify(jewelProvider, never()).write(any());
    }

    private UploadVideoOfJewel.Result handle(Video video) {
        return new UploadVideoOfJewel(jewelProvider, videoProvider).handle(new UploadVideoOfJewel.Command(jewelId, video));
    }

    private static Video video(byte[] content) {
        var video = new Video();
        video.setFormat("video/mp4");
        video.setContent(content);
        return video;
    }

}
