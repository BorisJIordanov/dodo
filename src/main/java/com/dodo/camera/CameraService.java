package com.dodo.camera;

import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Adds cameras, switches their source and turns them on and off while the application is running. */
@Service
@Transactional(propagation = Propagation.NEVER)
public class CameraService {

    private final CameraRepository cameras;
    private final ParkingLotRepository lots;
    private final VideoOpener opener;
    private final PlateReader reader;
    private final CameraGate gate;
    private final TransactionTemplate transaction;
    private final Map<UUID, CameraWatch> watches = new ConcurrentHashMap<>();

    CameraService(CameraRepository cameras, ParkingLotRepository lots, VideoOpener opener, PlateReader reader,
            CameraGate gate, TransactionTemplate transaction) {
        this.cameras = cameras;
        this.lots = lots;
        this.opener = opener;
        this.reader = reader;
        this.gate = gate;
        this.transaction = transaction;
    }

    public Camera add(UUID lotId, String name, CameraDirection direction, VideoSource source) {
        ParkingLot lot = lots.findById(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId));
        return cameras.save(new Camera(lot, name, direction, source));
    }

    public List<Camera> of(UUID lotId) {
        return cameras.findOf(lotId);
    }

    public CameraStatus statusOf(Camera camera) {
        CameraWatch watch = watches.get(camera.id());
        return watch == null ? CameraStatus.OFF : watch.status();
    }

    /** If the camera is on, it continues with the new source right away. */
    public synchronized Camera changeSource(UUID cameraId, VideoSource source) {
        return apply(change(cameraId, camera -> camera.changeSource(source)));
    }

    /** Turning on a camera that is already on starts its source again. */
    public synchronized Camera switchTo(UUID cameraId, boolean on) {
        return apply(change(cameraId, camera -> camera.switchTo(on)));
    }

    @EventListener(ApplicationReadyEvent.class)
    synchronized void resume() {
        cameras.findSwitchedOn().forEach(this::apply);
    }

    @PreDestroy
    synchronized void stopAll() {
        watches.values().forEach(CameraWatch::stop);
    }

    private Camera change(UUID cameraId, Consumer<Camera> change) {
        return transaction.execute(status -> {
            Camera camera = cameras.findWithLot(cameraId)
                    .orElseThrow(() -> new NotFoundException("Camera", cameraId));
            change.accept(camera);
            return camera;
        });
    }

    private Camera apply(Camera camera) {
        CameraWatch previous = watches.remove(camera.id());
        if (previous != null) {
            previous.stop();
        }
        if (camera.isSwitchedOn()) {
            CameraWatch watch = new CameraWatch(camera, opener, reader, gate, ended -> videoEnded(camera.id(), ended));
            watches.put(camera.id(), watch);
            Thread.ofPlatform().daemon().name("camera-" + camera.name()).start(watch);
        }
        return camera;
    }

    /** A finished video stays off, so it does not play again when the application restarts. */
    private synchronized void videoEnded(UUID cameraId, CameraWatch ended) {
        // Somebody may have switched the source in the meantime.
        if (watches.get(cameraId) == ended) {
            change(cameraId, camera -> camera.switchTo(false));
        }
    }
}
