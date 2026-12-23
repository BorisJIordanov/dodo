package com.dodo.camera;

import com.dodo.common.ConflictException;
import com.dodo.payment.PaymentOutcomeUnknownException;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.bytedeco.opencv.opencv_core.Mat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Watches one source until it is stopped or the video finishes. A changed source gets a new watch. */
final class CameraWatch implements Runnable {

    private static final Logger LOG = LoggerFactory.getLogger(CameraWatch.class);
    /** Reading four pictures a second is enough for a car at a barrier. */
    private static final Duration BETWEEN_READINGS = Duration.ofMillis(250);
    private static final Duration BEFORE_RETRY = Duration.ofSeconds(5);

    private final UUID lotId;
    private final CameraDirection direction;
    private final VideoSource source;
    private final VideoOpener opener;
    private final PlateReader reader;
    private final CameraGate gate;
    private final Consumer<CameraWatch> whenEnded;
    private final PlateVotes votes = new PlateVotes();
    private final CountDownLatch stopped = new CountDownLatch(1);
    private volatile CameraStatus status = CameraStatus.OFF.now(CameraState.CONNECTING, null);

    /** @param whenEnded called once if a video plays to its end or cannot be played */
    CameraWatch(Camera camera, VideoOpener opener, PlateReader reader, CameraGate gate,
            Consumer<CameraWatch> whenEnded) {
        this.lotId = camera.lot().id();
        this.direction = camera.direction();
        this.source = camera.source();
        this.opener = opener;
        this.reader = reader;
        this.gate = gate;
        this.whenEnded = whenEnded;
    }

    CameraStatus status() {
        return status;
    }

    /** Returns at once. A silent network source may take a few seconds to let go, but its cars no longer count. */
    void stop() {
        stopped.countDown();
    }

    @Override
    public void run() {
        try {
            do {
                watchOnce();
            } while (source.kind().isLive() && !waitUnlessStopped(BEFORE_RETRY));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!isStopped()) {
            whenEnded.accept(this);
        }
    }

    private void watchOnce() throws InterruptedException {
        try (Video video = opener.open(source)) {
            update(CameraState.WATCHING, null);
            play(video);
            if (source.kind().isLive()) {
                update(CameraState.FAILED, "The source stopped sending pictures");
            } else {
                update(CameraState.ENDED, null);
            }
        } catch (CameraException e) {
            update(CameraState.FAILED, e.getMessage());
        } catch (IOException e) {
            // The message may contain the link with its password, so it is logged only for debugging.
            LOG.warn("Cannot read from a camera of kind {}", source);
            LOG.debug("Camera problem", e);
            update(CameraState.FAILED, "The source does not answer");
        } catch (RuntimeException e) {
            LOG.error("Cannot read pictures from a camera of kind {}", source, e);
            update(CameraState.FAILED, "The pictures cannot be read");
        }
    }

    private void play(Video video) throws IOException, InterruptedException {
        long started = System.nanoTime();
        long firstPosition = -1;
        long nextReading = started;
        while (!isStopped()) {
            Mat picture = video.next();
            if (picture == null) {
                return;
            }
            if (!source.kind().isLive()) {
                // A video is played at its own speed, otherwise a car would be there for an instant only.
                firstPosition = firstPosition < 0 ? video.positionMillis() : firstPosition;
                long due = started + TimeUnit.MILLISECONDS.toNanos(video.positionMillis() - firstPosition);
                if (waitUnlessStopped(Duration.ofNanos(due - System.nanoTime()))) {
                    return;
                }
            }
            if (System.nanoTime() - nextReading >= 0) {
                nextReading = System.nanoTime() + BETWEEN_READINGS.toNanos();
                look(picture);
            }
        }
    }

    private void look(Mat picture) {
        Instant now = Instant.now();
        Optional<PlateReading> car = reader.read(picture).flatMap(reading -> votes.add(reading, now));
        if (car.isPresent() && !isStopped()) {
            status = status.recognised(car.get().plate().value(), handle(car.get()), now);
        }
    }

    private String handle(PlateReading car) {
        try {
            return gate.handle(lotId, direction, car);
        } catch (ConflictException refused) {
            return refused.getMessage();
        } catch (PaymentOutcomeUnknownException silentBank) {
            return "The bank did not answer, an operator has to try again";
        } catch (RuntimeException e) {
            // One car must not switch the camera off for the next ones.
            LOG.error("Cannot handle a recognised car", e);
            return "Something went wrong, an operator has to help";
        }
    }

    private void update(CameraState state, String problem) {
        status = status.now(state, problem);
    }

    private boolean isStopped() {
        return stopped.getCount() == 0;
    }

    private boolean waitUnlessStopped(Duration time) throws InterruptedException {
        return stopped.await(Math.max(0, time.toNanos()), TimeUnit.NANOSECONDS);
    }
}
