package com.dodo.recognition;

import com.dodo.vehicle.PlateNumber;

/** Reads a plate from a camera or another video source. */
public interface PlateRecognizer {

    PlateNumber readPlate();
}
