package com.dodo.camera;

import java.io.IOException;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.FrameGrabber;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;
import org.bytedeco.opencv.opencv_core.Mat;

/** Pictures that arrive one after another from any source. */
final class Video implements AutoCloseable {

    /** How long a network source may stay silent, in microseconds. */
    private static final String SILENCE_LIMIT = "10000000";

    private final FrameGrabber grabber;
    private final OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();

    private Video(FrameGrabber grabber) {
        this.grabber = grabber;
    }

    static Video webcam(int number) throws IOException {
        return start(new OpenCVFrameGrabber(number));
    }

    /** @param location a path or a link */
    static Video play(String location) throws IOException {
        FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(location);
        if (location.startsWith("rtsp:")) {
            grabber.setOption("rtsp_transport", "tcp");
            grabber.setOption("timeout", SILENCE_LIMIT);
        } else if (location.startsWith("http")) {
            grabber.setOption("rw_timeout", SILENCE_LIMIT);
        }
        return start(grabber);
    }

    private static Video start(FrameGrabber grabber) throws IOException {
        try {
            grabber.start();
            return new Video(grabber);
        } catch (FrameGrabber.Exception e) {
            grabber.close();
            throw e;
        }
    }

    /** @return the next picture, valid until the following call, or null at the end */
    Mat next() throws IOException {
        Frame frame = grabber instanceof FFmpegFrameGrabber video ? video.grabImage() : grabber.grab();
        return frame == null ? null : converter.convert(frame);
    }

    /** Where in the video the last picture is, in milliseconds. */
    long positionMillis() {
        return grabber.getTimestamp() / 1000;
    }

    @Override
    public void close() throws IOException {
        converter.close();
        grabber.close();
    }
}
