package com.moko.mk03ye060.activity;

import static com.moko.mk03ye060.AppConstants.TIME_OUT;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.moko.mk03ye060.AppConstants;
import com.moko.mk03ye060.R;
import com.moko.mk03ye060.activity.set.DeviceSettingActivity;
import com.moko.mk03ye060.adapter.ScanDeviceAdapter;
import com.moko.mk03ye060.adapter.WifiFilterUploadAdapter;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityDetailMk03ye060Binding;
import com.moko.mk03ye060.db.DBTools;
import com.moko.mk03ye060.entity.MQTTConfig;
import com.moko.mk03ye060.entity.MokoDevice;
import com.moko.mk03ye060.entity.WifiFilterUploadBean;
import com.moko.mk03ye060.utils.SPUtiles;
import com.moko.mk03ye060.utils.ToastUtils;
import com.moko.support.mk03ye060.MQTTConstants;
import com.moko.support.mk03ye060.MQTTSupport;
import com.moko.support.mk03ye060.entity.BXPButtonInfo;
import com.moko.support.mk03ye060.entity.BleConnectedList;
import com.moko.support.mk03ye060.entity.MsgNotify;
import com.moko.support.mk03ye060.entity.MsgReadResult;
import com.moko.support.mk03ye060.entity.OtherDeviceInfo;
import com.moko.support.mk03ye060.event.DeviceModifyNameEvent;
import com.moko.support.mk03ye060.event.DeviceOnlineEvent;
import com.moko.support.mk03ye060.event.MQTTMessageArrivedEvent;

import org.eclipse.paho.client.mqttv3.MqttException;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

public class DeviceDetailActivity extends BaseActivity<ActivityDetailMk03ye060Binding> {
    public static final String TAG = DeviceDetailActivity.class.getSimpleName();
    private MokoDevice mMokoDevice;
    private MQTTConfig appMqttConfig;
    private String mAppTopic;
    private ScanDeviceAdapter mAdapter;
    private WifiFilterUploadAdapter wifiAdapter;
    private final List<String> mScanDevices = new LinkedList<>();
    private Handler mHandler;
    private BXPButtonInfo mConnectedBXPButtonInfo;
    private final List<WifiFilterUploadBean.WifiData> wifiData = new LinkedList<>();
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    @Override
    protected void onCreate() {
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        String mqttConfigAppStr = SPUtiles.getStringValue(this, AppConstants.SP_KEY_MQTT_CONFIG_APP, "");
        appMqttConfig = new Gson().fromJson(mqttConfigAppStr, MQTTConfig.class);
        mAppTopic = TextUtils.isEmpty(appMqttConfig.topicPublish) ? mMokoDevice.topicSubscribe : appMqttConfig.topicPublish;
        mHandler = new Handler(Looper.getMainLooper());

        mBind.tvDeviceName.setText(mMokoDevice.name);
        mBind.tvWifiFilterUpload.setOnClickListener(v -> startActivity(WifiScanFilterActivity.class));
        mBind.tvScanDeviceTotal.setText("Total 0 pieces of data");
    }

    @Override
    protected ActivityDetailMk03ye060Binding getViewBinding() {
        return ActivityDetailMk03ye060Binding.inflate(getLayoutInflater());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        XLog.i(TAG + "-->onNewIntent...");
        setIntent(intent);
    }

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
        if (msg_id == MQTTConstants.NOTIFY_MSG_ID_BLE_SCAN_RESULT) {
            Type type = new TypeToken<MsgNotify<List<JsonObject>>>() {
            }.getType();
            MsgNotify<List<JsonObject>> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            //蓝牙扫描上报
            if (null == mAdapter) {
                mScanDevices.clear();
                wifiAdapter = null;
                mAdapter = new ScanDeviceAdapter();
                mAdapter.openLoadAnimation();
                mBind.rvDevices.setAdapter(mAdapter);
                mAdapter.setNewData(mScanDevices);
            }
            mBind.tvManageDevices.setVisibility(View.VISIBLE);
            mBind.tvUpdateTime.setVisibility(View.GONE);
            for (JsonObject jsonObject : result.data) {
                mScanDevices.add(0, jsonObject.toString());
            }
            mBind.tvScanDeviceTotal.setText(getString(R.string.scan_device_total, mScanDevices.size()));
            mAdapter.replaceData(mScanDevices);
        } else if (msg_id == MQTTConstants.NOTIFY_MSG_ID_WIFI_FILTER_UPLOAD) {
            //wifi扫描上报
            Type type = new TypeToken<MsgNotify<WifiFilterUploadBean>>() {
            }.getType();
            MsgNotify<WifiFilterUploadBean> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;

            mBind.tvManageDevices.setVisibility(View.GONE);
            mBind.tvUpdateTime.setVisibility(View.VISIBLE);
            if (null == wifiAdapter) {
                wifiData.clear();
                wifiAdapter = new WifiFilterUploadAdapter();
                mAdapter = null;
                wifiAdapter.openLoadAnimation();
                mBind.rvDevices.setAdapter(wifiAdapter);
                wifiAdapter.setNewData(wifiData);
            }
            String lastTime = sdf.format(new Date(result.data.timestamp));
            wifiData.addAll(0, result.data.wifi_data);
            mBind.tvUpdateTime.setText("Last update time：" + lastTime);
            mBind.tvScanDeviceTotal.setText("Total " + wifiData.size() + " pieces of data");
            wifiAdapter.replaceData(wifiData);
        } else if (msg_id == MQTTConstants.READ_MSG_ID_BLE_CONNECTED_LIST) {
            Type type = new TypeToken<MsgReadResult<BleConnectedList>>() {
            }.getType();
            MsgReadResult<BleConnectedList> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            if (result.data.ble_conn_list != null && !result.data.ble_conn_list.isEmpty()) {
                // 当前连接的设备有值
                BleConnectedList.BleDevice bleDevice = result.data.ble_conn_list.get(0);
                // 根据类型请求不同数据
                if (bleDevice.type == 1) {
                    mConnectedBXPButtonInfo = new BXPButtonInfo();
                    readBXPButtonInfo(bleDevice.mac);
                } else {
                    readOtherInfo(bleDevice.mac);
                }
            } else {
                Intent intent = new Intent(this, BleManagerActivity.class);
                intent.putExtra(AppConstants.EXTRA_KEY_DEVICE, mMokoDevice);
                startActivity(intent);
            }
        } else if (msg_id == MQTTConstants.NOTIFY_MSG_ID_BLE_BXP_BUTTON_INFO) {
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            Type type = new TypeToken<MsgNotify<BXPButtonInfo>>() {
            }.getType();
            MsgNotify<BXPButtonInfo> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            BXPButtonInfo bxpButtonInfo = result.data;
            if (bxpButtonInfo.result_code != 0) {
                ToastUtils.showToast(this, "Setup failed");
                return;
            }
            mConnectedBXPButtonInfo.mac = bxpButtonInfo.mac;
            mConnectedBXPButtonInfo.product_model = bxpButtonInfo.product_model;
            mConnectedBXPButtonInfo.company_name = bxpButtonInfo.company_name;
            mConnectedBXPButtonInfo.hardware_version = bxpButtonInfo.hardware_version;
            mConnectedBXPButtonInfo.software_version = bxpButtonInfo.software_version;
            mConnectedBXPButtonInfo.firmware_version = bxpButtonInfo.firmware_version;
            readBXPButtonStatus(bxpButtonInfo.mac);
        } else if (msg_id == MQTTConstants.NOTIFY_MSG_ID_BLE_BXP_BUTTON_STATUS) {
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            Type type = new TypeToken<MsgNotify<BXPButtonInfo>>() {
            }.getType();
            MsgNotify<BXPButtonInfo> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            BXPButtonInfo bxpButtonInfo = result.data;
            if (bxpButtonInfo.result_code != 0) {
                ToastUtils.showToast(this, "Setup failed");
                return;
            }
            mConnectedBXPButtonInfo.battery_v = bxpButtonInfo.battery_v;
            mConnectedBXPButtonInfo.single_alarm_num = bxpButtonInfo.single_alarm_num;
            mConnectedBXPButtonInfo.double_alarm_num = bxpButtonInfo.double_alarm_num;
            mConnectedBXPButtonInfo.long_alarm_num = bxpButtonInfo.long_alarm_num;
            mConnectedBXPButtonInfo.alarm_status = bxpButtonInfo.alarm_status;
            ToastUtils.showToast(this, "Setup succeed");
            Intent intent = new Intent(this, BXPButtonInfoActivity.class);
            intent.putExtra(AppConstants.EXTRA_KEY_DEVICE, mMokoDevice);
            intent.putExtra(AppConstants.EXTRA_KEY_BXP_BUTTON_INFO, mConnectedBXPButtonInfo);
            startActivity(intent);
        } else if (msg_id == MQTTConstants.NOTIFY_MSG_ID_BLE_OTHER_INFO) {
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            Type type = new TypeToken<MsgNotify<OtherDeviceInfo>>() {
            }.getType();
            MsgNotify<OtherDeviceInfo> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            OtherDeviceInfo otherDeviceInfo = result.data;
            if (otherDeviceInfo.result_code != 0) {
                ToastUtils.showToast(this, "Setup failed");
                return;
            }
            ToastUtils.showToast(this, "Setup succeed");
            Intent intent = new Intent(this, BleOtherInfoActivity.class);
            intent.putExtra(AppConstants.EXTRA_KEY_DEVICE, mMokoDevice);
            intent.putExtra(AppConstants.EXTRA_KEY_OTHER_DEVICE_INFO, otherDeviceInfo);
            startActivity(intent);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onDeviceModifyNameEvent(DeviceModifyNameEvent event) {
        // 修改了设备名称
        MokoDevice device = DBTools.getInstance(getApplicationContext()).selectDevice(mMokoDevice.mac);
        mMokoDevice.name = device.name;
        mBind.tvDeviceName.setText(mMokoDevice.name);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onDeviceOnlineEvent(DeviceOnlineEvent event) {
        String mac = event.getMac();
        if (!mMokoDevice.mac.equals(mac)) return;
        boolean online = event.isOnline();
        if (!online) {
            ToastUtils.showToast(this, "device is off-line");
            finish();
        }
    }

    public void onBack(View view) {
        finish();
    }

    public void onDeviceSetting(View view) {
        startActivity(DeviceSettingActivity.class);
    }

    public void onPowerMeteringSetting(View view) {
        startActivity(PowerMeteringActivity.class);
    }

    public void onScannerOptionSetting(View view) {
        startActivity(ScannerUploadOptionActivity.class);
    }

    private void startActivity(Class<?> clazz) {
        if (isWindowLocked()) return;
        // 获取扫描过滤
        if (!MQTTSupport.getInstance().isConnected()) {
            ToastUtils.showToast(this, R.string.network_error);
            return;
        }
        Intent i = new Intent(this, clazz);
        i.putExtra(AppConstants.EXTRA_KEY_DEVICE, mMokoDevice);
        startActivity(i);
    }

    public void onManageBleDevices(View view) {
        if (isWindowLocked()) return;
        // 设置扫描间隔
        if (!MQTTSupport.getInstance().isConnected()) {
            ToastUtils.showToast(this, R.string.network_error);
            return;
        }
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            ToastUtils.showToast(this, "Set up failed");
        }, TIME_OUT);
        showLoadingProgressDialog();
        getBleConnectedList();
    }

    private void getBleConnectedList() {
        int msgId = MQTTConstants.READ_MSG_ID_BLE_CONNECTED_LIST;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private void readOtherInfo(String mac) {
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            ToastUtils.showToast(this, "Setup failed");
        }, TIME_OUT);
        showLoadingProgressDialog();
        getOtherInfo(mac);
    }

    private void getOtherInfo(String mac) {
        int msgId = MQTTConstants.CONFIG_MSG_ID_BLE_OTHER_INFO;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("mac", mac);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    public void readBXPButtonInfo(String mac) {
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            ToastUtils.showToast(this, "Setup failed");
        }, TIME_OUT);
        showLoadingProgressDialog();
        getBXPButtonInfo(mac);
    }

    private void getBXPButtonInfo(String mac) {
        int msgId = MQTTConstants.CONFIG_MSG_ID_BLE_BXP_BUTTON_INFO;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("mac", mac);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    public void readBXPButtonStatus(String mac) {
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            ToastUtils.showToast(this, "Setup failed");
        }, TIME_OUT);
        showLoadingProgressDialog();
        getBXPButtonStatus(mac);
    }

    private void getBXPButtonStatus(String mac) {
        int msgId = MQTTConstants.CONFIG_MSG_ID_BLE_BXP_BUTTON_STATUS;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("mac", mac);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }
}
