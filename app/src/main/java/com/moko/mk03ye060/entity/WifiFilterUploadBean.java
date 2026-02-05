package com.moko.mk03ye060.entity;

import java.util.List;

/**
 * @author: jun.liu
 * @date: 2025/5/7 15:43
 * @des:
 */
public class WifiFilterUploadBean {
    public long timestamp;
    public List<WifiData> wifi_data;

    public static class WifiData {
        public String ssid;
        public String wifi_mac;
        public int rssi;
        public int channel;
    }
}
