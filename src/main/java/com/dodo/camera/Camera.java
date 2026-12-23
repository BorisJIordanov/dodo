package com.dodo.camera;

import com.dodo.common.PersistentEntity;
import com.dodo.lot.ParkingLot;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.Objects;

/** A camera at the entry or the exit of a lot. Its source can be changed at any time. */
@Entity
public class Camera extends PersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id")
    private ParkingLot lot;
    private String name;
    @Enumerated(EnumType.STRING)
    private CameraDirection direction;
    @Embedded
    private VideoSource source;
    private boolean switchedOn;

    protected Camera() {
    }

    /** A new camera is off until somebody switches it on. */
    public Camera(ParkingLot lot, String name, CameraDirection direction, VideoSource source) {
        this.lot = Objects.requireNonNull(lot, "lot");
        this.name = Objects.requireNonNull(name, "name");
        this.direction = Objects.requireNonNull(direction, "direction");
        this.source = Objects.requireNonNull(source, "source");
    }

    void changeSource(VideoSource newSource) {
        source = Objects.requireNonNull(newSource, "newSource");
    }

    void switchTo(boolean on) {
        switchedOn = on;
    }

    public ParkingLot lot() {
        return lot;
    }

    public String name() {
        return name;
    }

    public CameraDirection direction() {
        return direction;
    }

    public VideoSource source() {
        return source;
    }

    public boolean isSwitchedOn() {
        return switchedOn;
    }
}
