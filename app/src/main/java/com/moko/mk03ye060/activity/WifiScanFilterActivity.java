package com.moko.mk03ye060.activity;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.moko.ble.lib.MokoConstants;
import com.moko.ble.lib.event.ConnectStatusEvent;
import com.moko.ble.lib.event.OrderTaskResponseEvent;
import com.moko.ble.lib.task.OrderTask;
import com.moko.ble.lib.task.OrderTaskResponse;
import com.moko.ble.lib.utils.MokoUtils;
import com.moko.mk03ye060.AppConstants;
import com.moko.mk03ye060.R;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityWifiScanFilterBinding;
import com.moko.mk03ye060.dialog.BottomDialog;
import com.moko.mk03ye060.entity.MQTTConfig;
import com.moko.mk03ye060.entity.MokoDevice;
import com.moko.mk03ye060.utils.SPUtiles;
import com.moko.mk03ye060.utils.ToastUtils;
import com.moko.support.mk03ye060.MQTTConstants;
import com.moko.support.mk03ye060.MQTTSupport;
import com.moko.support.mk03ye060.MokoSupport;
import com.moko.support.mk03ye060.OrderTaskAssembler;
import com.moko.support.mk03ye060.entity.MsgConfigResult;
import com.moko.support.mk03ye060.entity.MsgReadResult;
import com.moko.support.mk03ye060.entity.OrderCHAR;
import com.moko.support.mk03ye060.entity.ParamsKeyEnum;
import com.moko.support.mk03ye060.event.DeviceOnlineEvent;
import com.moko.support.mk03ye060.event.MQTTMessageArrivedEvent;

import org.eclipse.paho.client.mqttv3.MqttException;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * @author: jun.liu
 * @date: 2025/5/6 19:07
 * @des:
 */
public class WifiScanFilterActivity extends BaseActivity<ActivityWifiScanFilterBinding> implements SeekBar.OnSeekBarChangeListener {
    private boolean savedParamsError;
    private final List<String> filterMacAddress = new ArrayList<>();
    private MokoDevice mMokoDevice;
    private MQTTConfig appMqttConfig;
    private String mAppTopic;
    private Handler mHandler;
    private final String[] wifiBandArray = {"2.4GHZ & 5GHZ", "2.4GHZ Only", "5GHZ Only"};
    private int wifiBandSelected;

    @Override
    protected ActivityWifiScanFilterBinding getViewBinding() {
        return ActivityWifiScanFilterBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate() {
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        if (null != mMokoDevice) {
            String mqttConfigAppStr = SPUtiles.getStringValue(this, AppConstants.SP_KEY_MQTT_CONFIG_APP, "");
            appMqttConfig = new Gson().fromJson(mqttConfigAppStr, MQTTConfig.class);
            mAppTopic = TextUtils.isEmpty(appMqttConfig.topicPublish) ? mMokoDevice.topicSubscribe : appMqttConfig.topicPublish;
            mHandler = new Handler(Looper.getMainLooper());
        }
        if (null == mMokoDevice) {
            showLoadingProgressDialog();
            List<OrderTask> orderTasks = new ArrayList<>(5);
            orderTasks.add(OrderTaskAssembler.getWifiFilterBand());
            orderTasks.add(OrderTaskAssembler.getWifiFilterRSSI());
            orderTasks.add(OrderTaskAssembler.getWifiFilterMacPrecise());
            orderTasks.add(OrderTaskAssembler.getWifiFilterMacReverse());
            orderTasks.add(OrderTaskAssembler.getWifiFilterMacRules());
            MokoSupport.getInstance().sendOrder(orderTasks.toArray(new OrderTask[0]));
        } else {
            mHandler.postDelayed(() -> {
                dismissLoadingProgressDialog();
                finish();
            }, 30 * 1000);
            getFilterBand();
        }
        mBind.sbRssiFilter.setOnSeekBarChangeListener(this);
        mBind.tvFilterBand.setOnClickListener(v -> onFilterBandClick());
    }

    @Subscribe(threadMode = ThreadMode.POSTING, priority = 100)
    public void onConnectStatusEvent(ConnectStatusEvent event) {
        String action = event.getAction();
        if (MokoConstants.ACTION_DISCONNECTED.equals(action)) {
            runOnUiThread(() -> {
                dismissLoadingProgressDialog();
                finish();
            });
        }
    }

    @SuppressLint("DefaultLocale")
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onOrderTaskResponseEvent(OrderTaskResponseEvent event) {
        final String action = event.getAction();
        if (MokoConstants.ACTION_ORDER_FINISH.equals(action)) {
            dismissLoadingProgressDialog();
        }
        if (MokoConstants.ACTION_ORDER_RESULT.equals(action)) {
            OrderTaskResponse response = event.getResponse();
            OrderCHAR orderCHAR = (OrderCHAR) response.orderCHAR;
            byte[] value = response.responseValue;
            if (orderCHAR == OrderCHAR.CHAR_PARAMS) {
                if (value.length >= 4) {
                    int header = value[0] & 0xFF;// 0xED
                    int flag = value[1] & 0xFF;// read or write
                    int cmd = value[2] & 0xFF;
                    if (header == 0xED) {
                        ParamsKeyEnum configKeyEnum = ParamsKeyEnum.fromParamKey(cmd);
                        if (configKeyEnum == null) {
                            return;
                        }
                        int length = value[3] & 0xFF;
                        if (flag == 0x01) {
                            // write
                            int result = value[4] & 0xFF;
                            switch (configKeyEnum) {
                                case KEY_WIFI_FILTER_BAND:
                                case KEY_WIFI_FILTER_RSSI:
                                case KEY_WIFI_FILTER_MAC_PRECISE:
                                case KEY_WIFI_FILTER_MAC_REVERSE:
                                    savedParamsError = result != 1;
                                    break;
                                case KEY_WIFI_FILTER_MAC_RULES:
                                    savedParamsError = result != 1;
                                    if (savedParamsError) {
                                        ToastUtils.showToast(this, "Setup failed！");
                                    } else {
                                        ToastUtils.showToast(this, "Setup succeed！");
                                    }
                                    break;
                            }
                        } else if (flag == 0x00) {
                            if (length == 0) return;
                            // read
                            switch (configKeyEnum) {
                                case KEY_WIFI_FILTER_BAND:
                                    int wifiScan24G = value[4] & 0x01;
                                    int wifiScan5G = (value[4] >> 1) & 0x01;
                                    if (wifiScan24G == 1 && wifiScan5G == 1) {
                                        wifiBandSelected = 0;
                                    } else if (wifiScan24G == 1 && wifiScan5G == 0) {
                                        wifiBandSelected = 1;
                                    } else if (wifiScan24G == 0 && wifiScan5G == 1) {
                                        wifiBandSelected = 2;
                                    }
                                    mBind.tvFilterBand.setText(wifiBandArray[wifiBandSelected]);
                                    break;
                                case KEY_WIFI_FILTER_RSSI:
                                    final int rssi = value[4];
                                    int progress = rssi + 100;
                                    mBind.sbRssiFilter.setProgress(progress);
                                    mBind.tvRssiFilterTips.setText(getString(R.string.ble_fix_filter, rssi));
                                    break;
                                case KEY_WIFI_FILTER_MAC_PRECISE:
                                    mBind.cbPreciseMatch.setChecked(value[4] == 1);
                                    break;
                                case KEY_WIFI_FILTER_MAC_REVERSE:
                                    mBind.cbReverseFilter.setChecked(value[4] == 1);
                                    break;
                                case KEY_WIFI_FILTER_MAC_RULES:
                                    filterMacAddress.clear();
                                    byte[] macBytes = Arrays.copyOfRange(value, 4, 4 + length);
                                    for (int i = 0, l = macBytes.length; i < l; ) {
                                        int macLength = macBytes[i] & 0xFF;
                                        i++;
                                        filterMacAddress.add(MokoUtils.bytesToHexString(Arrays.copyOfRange(macBytes, i, i + macLength)));
                                        i += macLength;
                                    }
                                    for (int i = 0, l = filterMacAddress.size(); i < l; i++) {
                                        String macAddress = filterMacAddress.get(i);
                                        View v = LayoutInflater.from(this).inflate(R.layout.item_mac_address_filter, mBind.llMacAddress, false);
                                        TextView title = v.findViewById(R.id.tv_mac_address_title);
                                        EditText etMacAddress = v.findViewById(R.id.et_mac_address);
                                        title.setText(String.format("MAC %d", i + 1));
                                        etMacAddress.setText(macAddress);
                                        etMacAddress.setSelection(etMacAddress.getText().length());
                                        mBind.llMacAddress.addView(v);
                                    }
                                    break;
                            }
                        }
                    }
                }
            }
        }
    }

    private void onFilterBandClick() {
        if (isWindowLocked()) return;
        BottomDialog dialog = new BottomDialog();
        dialog.setDatas(new ArrayList<>(Arrays.asList(wifiBandArray)), wifiBandSelected);
        dialog.setListener(value -> {
            wifiBandSelected = value;
            mBind.tvFilterBand.setText(wifiBandArray[value]);
        });
        dialog.show(getSupportFragmentManager());
    }

    public void onSave(View view) {
        if (isWindowLocked()) return;
        if (isValid()) {
            if (null == mMokoDevice) {
                showLoadingProgressDialog();
                savedParamsError = false;
                int wifi24G = 0;
                int wifi5G = 0;
                if (wifiBandSelected == 0) {
                    wifi24G = 1;
                    wifi5G = 1;
                } else if (wifiBandSelected == 1) {
                    wifi24G = 1;
                } else {
                    wifi5G = 1;
                }
                int result = (wifi24G == 1 ? 1 : 0) | (wifi5G == 1 ? 1 << 1 : 0);
                List<OrderTask> orderTasks = new ArrayList<>(5);
                orderTasks.add(OrderTaskAssembler.setFilterWifiBand(result));
                orderTasks.add(OrderTaskAssembler.setWifiFilterRSSI(mBind.sbRssiFilter.getProgress() - 100));
                orderTasks.add(OrderTaskAssembler.setWifiFilterMacPrecise(mBind.cbPreciseMatch.isChecked() ? 1 : 0));
                orderTasks.add(OrderTaskAssembler.setWifiFilterMacReverse(mBind.cbReverseFilter.isChecked() ? 1 : 0));
                orderTasks.add(OrderTaskAssembler.setWifiFilterMacRules(filterMacAddress));
                MokoSupport.getInstance().sendOrder(orderTasks.toArray(new OrderTask[]{}));
            } else {
                mHandler.postDelayed(() -> {
                    dismissLoadingProgressDialog();
                    finish();
                }, 30 * 1000);
                setFilterBand();
            }
        } else {
            ToastUtils.showToast(this, "Para error!");
        }
    }

    private boolean isValid() {
        final int c = mBind.llMacAddress.getChildCount();
        filterMacAddress.clear();
        if (c > 0) {
            for (int i = 0; i < c; i++) {
                View v = mBind.llMacAddress.getChildAt(i);
                EditText etMacAddress = v.findViewById(R.id.et_mac_address);
                final String macAddress = etMacAddress.getText().toString();
                if (TextUtils.isEmpty(macAddress)) {
                    return false;
                }
                int length = macAddress.length();
                if (length % 2 != 0 || length > 12) {
                    return false;
                }
                filterMacAddress.add(macAddress);
            }
        }
        return true;
    }

    public void onBack(View view) {
        finish();
    }

    @SuppressLint("DefaultLocale")
    public void onAdd(View view) {
        if (isWindowLocked()) return;
        int count = mBind.llMacAddress.getChildCount();
        if (count > 9) {
            ToastUtils.showToast(this, "You can set up to 10 filters!");
            return;
        }
        View v = LayoutInflater.from(this).inflate(R.layout.item_mac_address_filter, mBind.llMacAddress, false);
        TextView title = v.findViewById(R.id.tv_mac_address_title);
        title.setText(String.format("MAC %d", count + 1));
        mBind.llMacAddress.addView(v);
    }

    public void onDel(View view) {
        if (isWindowLocked()) return;
        final int c = mBind.llMacAddress.getChildCount();
        if (c == 0) {
            ToastUtils.showToast(this, "There are currently no filters to delete");
            return;
        }
        int count = mBind.llMacAddress.getChildCount();
        if (count > 0) {
            mBind.llMacAddress.removeViewAt(count - 1);
        }
    }

    private void getFilterBand() {
        showLoadingProgressDialog();
        int msgId = MQTTConstants.READ_MSG_ID_WIFI_BAND;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private void setFilterBand() {
        int msgId = MQTTConstants.CONFIG_MSG_ID_WIFI_BAND;
        JsonObject jsonObject = new JsonObject();
        int wifi24G = 0;
        int wifi5G = 0;
        if (wifiBandSelected == 0) {
            wifi24G = 1;
            wifi5G = 1;
        } else if (wifiBandSelected == 1) {
            wifi24G = 1;
        } else {
            wifi5G = 1;
        }
        jsonObject.addProperty("wifi_scan_2_4G", wifi24G);
        jsonObject.addProperty("wifi_scan_5G", wifi5G);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    @Override
    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        int rssi = progress - 100;
        mBind.tvRssiFilterValue.setText(String.format(Locale.getDefault(), "%ddBm", rssi));
        mBind.tvRssiFilterTips.setText(getString(R.string.ble_fix_filter, rssi));
    }

    @Override
    public void onStartTrackingTouch(SeekBar seekBar) {

    }

    @Override
    public void onStopTrackingTouch(SeekBar seekBar) {

    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onDeviceOnlineEvent(DeviceOnlineEvent event) {
        super.offline(event, mMokoDevice.mac);
    }

    @SuppressLint("DefaultLocale")
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onMQTTMessageArrivedEvent(MQTTMessageArrivedEvent event) {
        // 更新所有设备的网络状态
        final String message = event.getMessage();
        if (TextUtils.isEmpty(message)) return;
        int msg_id;
        try {
            JsonObject object = new Gson().fromJson(message, JsonObject.class);
            JsonElement element = object.get("msg_id");
            msg_id = element.getAsInt();
        } catch (Exception e) {
            XLog.e(e);
            return;
        }
        if (msg_id == MQTTConstants.READ_MSG_ID_WIFI_BAND) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            int wifiScan24G = result.data.get("wifi_scan_2_4G").getAsInt();
            int wifiScan5G = result.data.get("wifi_scan_5G").getAsInt();
            if (wifiScan24G == 1 && wifiScan5G == 1) {
                wifiBandSelected = 0;
            } else if (wifiScan24G == 1 && wifiScan5G == 0) {
                wifiBandSelected = 1;
            } else if (wifiScan24G == 0 && wifiScan5G == 1) {
                wifiBandSelected = 2;
            }
            mBind.tvFilterBand.setText(wifiBandArray[wifiBandSelected]);
            getWifiFilterRssi();
        } else if (msg_id == MQTTConstants.READ_MSG_ID_WIFI_FILTER_RSSI) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            int rssi = result.data.get("rssi").getAsInt();
            int progress = rssi + 100;
            mBind.sbRssiFilter.setProgress(progress);
            mBind.tvRssiFilterTips.setText(getString(R.string.ble_fix_filter, rssi));
            getWifiFilterMac();
        } else if (msg_id == MQTTConstants.READ_MSG_ID_WIFI_FILTER_MAC) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            mBind.cbPreciseMatch.setChecked(result.data.get("precise").getAsInt() == 1);
            mBind.cbReverseFilter.setChecked(result.data.get("reverse").getAsInt() == 1);
            JsonArray macList = result.data.getAsJsonArray("mac");
            int number = macList.size();
            filterMacAddress.clear();
            if (number != 0) {
                int index = 1;
                for (JsonElement jsonElement : macList) {
                    filterMacAddress.add(jsonElement.getAsString());
                    String macAddress = jsonElement.getAsString();
                    View v = LayoutInflater.from(this).inflate(R.layout.item_mac_address_filter, mBind.llMacAddress, false);
                    TextView title = v.findViewById(R.id.tv_mac_address_title);
                    EditText etMacAddress = v.findViewById(R.id.et_mac_address);
                    title.setText(String.format("MAC %d", index));
                    etMacAddress.setText(macAddress);
                    mBind.llMacAddress.addView(v);
                    index++;
                }
            }
        } else if (msg_id == MQTTConstants.CONFIG_MSG_ID_WIFI_BAND) {
            Type type = new TypeToken<MsgConfigResult<?>>() {
            }.getType();
            MsgConfigResult<?> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            if (result.result_code == 0) {
                setWifiFilterRssi();
            } else {
                dismissLoadingProgressDialog();
                mHandler.removeMessages(0);
                ToastUtils.showToast(this, "Set up failed");
            }
        } else if (msg_id == MQTTConstants.CONFIG_MSG_ID_WIFI_FILTER_RSSI) {
            Type type = new TypeToken<MsgConfigResult<?>>() {
            }.getType();
            MsgConfigResult<?> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            if (result.result_code == 0) {
                setWifiFilterMac();
            } else {
                dismissLoadingProgressDialog();
                mHandler.removeMessages(0);
                ToastUtils.showToast(this, "Set up failed");
            }
        } else if (msg_id == MQTTConstants.CONFIG_MSG_ID_WIFI_FILTER_MAC) {
            Type type = new TypeToken<MsgConfigResult<?>>() {
            }.getType();
            MsgConfigResult<?> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            if (result.result_code == 0) {
                ToastUtils.showToast(this, "Set up succeed");
            } else {
                ToastUtils.showToast(this, "Set up failed");
            }
        }
    }

    private void getWifiFilterRssi() {
        showLoadingProgressDialog();
        int msgId = MQTTConstants.READ_MSG_ID_WIFI_FILTER_RSSI;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private void getWifiFilterMac() {
        int msgId = MQTTConstants.READ_MSG_ID_WIFI_FILTER_MAC;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private void setWifiFilterRssi() {
        showLoadingProgressDialog();
        int msgId = MQTTConstants.CONFIG_MSG_ID_WIFI_FILTER_RSSI;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("rssi", mBind.sbRssiFilter.getProgress() - 100);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private void setWifiFilterMac() {
        int msgId = MQTTConstants.CONFIG_MSG_ID_WIFI_FILTER_MAC;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("precise", mBind.cbPreciseMatch.isChecked() ? 1 : 0);
        jsonObject.addProperty("reverse", mBind.cbReverseFilter.isChecked() ? 1 : 0);
        JsonArray macList = new JsonArray();
        for (String mac : filterMacAddress)
            macList.add(mac);
        jsonObject.add("mac", macList);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }
}
