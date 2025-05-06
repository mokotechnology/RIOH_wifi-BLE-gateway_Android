package com.moko.support.mk03ye060.callback;

import com.moko.support.mk03ye060.entity.DeviceInfo;

public interface MokoScanDeviceCallback {
    void onStartScan();

    void onScanDevice(DeviceInfo device);

    void onStopScan();
}
