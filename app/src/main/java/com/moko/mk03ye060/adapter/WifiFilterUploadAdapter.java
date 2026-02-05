package com.moko.mk03ye060.adapter;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.moko.mk03ye060.R;
import com.moko.mk03ye060.entity.WifiFilterUploadBean;

/**
 * @author: jun.liu
 * @date: 2025/5/7 15:34
 * @des:
 */
public class WifiFilterUploadAdapter extends BaseQuickAdapter<WifiFilterUploadBean.WifiData, BaseViewHolder> {
    public WifiFilterUploadAdapter() {
        super(R.layout.item_wifi_filter_upload);
    }

    @Override
    protected void convert(BaseViewHolder helper, WifiFilterUploadBean.WifiData item) {
        helper.setText(R.id.tvContent, "SSID : " + item.ssid + ", Wifi_Mac : " + item.wifi_mac + ", RSSI : " + item.rssi + ", channel : " + item.channel);
    }
}
