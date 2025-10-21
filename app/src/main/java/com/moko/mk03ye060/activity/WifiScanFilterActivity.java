package com.moko.mk03ye060.activity;

import static com.moko.mk03ye060.AppConstants.TIME_OUT;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.SeekBar;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.moko.mk03ye060.AppConstants;
import com.moko.mk03ye060.R;
import com.moko.mk03ye060.activity.filter.FilterAdvNameActivity;
import com.moko.mk03ye060.activity.filter.FilterMacAddressActivity;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityWifiScanFilterBinding;
import com.moko.mk03ye060.dialog.BottomDialog;
import com.moko.mk03ye060.entity.MQTTConfig;
import com.moko.mk03ye060.entity.MokoDevice;
import com.moko.mk03ye060.utils.SPUtiles;
import com.moko.mk03ye060.utils.ToastUtils;
import com.moko.support.mk03ye060.MQTTConstants;
import com.moko.support.mk03ye060.MQTTSupport;
import com.moko.support.mk03ye060.entity.MsgConfigResult;
import com.moko.support.mk03ye060.entity.MsgReadResult;
import com.moko.support.mk03ye060.event.DeviceOnlineEvent;
import com.moko.support.mk03ye060.event.MQTTMessageArrivedEvent;

import org.eclipse.paho.client.mqttv3.MqttException;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/**
 * @author: jun.liu
 * @date: 2025/5/6 19:07
 * @des:
 */
public class WifiScanFilterActivity extends BaseActivity<ActivityWifiScanFilterBinding> implements SeekBar.OnSeekBarChangeListener {
    private MokoDevice mMokoDevice;
    private MQTTConfig appMqttConfig;
    private String mAppTopic;
    private Handler mHandler;
    private final String[] mValues = {"none", "MAC", "SSID", "MAC & SSID", "MAC | SSID"};
    private int mSelected;

    @Override
    protected ActivityWifiScanFilterBinding getViewBinding() {
        return ActivityWifiScanFilterBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate() {
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        String mqttConfigAppStr = SPUtiles.getStringValue(this, AppConstants.SP_KEY_MQTT_CONFIG_APP, "");
        appMqttConfig = new Gson().fromJson(mqttConfigAppStr, MQTTConfig.class);
        mAppTopic = TextUtils.isEmpty(appMqttConfig.topicPublish) ? mMokoDevice.topicSubscribe : appMqttConfig.topicPublish;
        mBind.tvTitle.setText(mMokoDevice.name);
        mHandler = new Handler(Looper.getMainLooper());
        getFilterLogic();
        mBind.sbRssiFilter.setOnSeekBarChangeListener(this);
        mBind.tvFilterLogic.setOnClickListener(v -> onFilterLogicClick());
        mBind.tvFilterMac.setOnClickListener(v -> startActivity(FilterMacAddressActivity.class));
        mBind.tvFilterSSidName.setOnClickListener(v -> startActivity(FilterAdvNameActivity.class));
        mBind.tvFilterScanChannel.setOnClickListener(v -> startActivity(ScanChannelActivity.class));
        mBind.tvChannelDwellTime.setOnClickListener(v -> startActivity(ChannelDwellTimeActivity.class));
    }

    private void startActivity(Class<?> clazz) {
        if (isWindowLocked()) return;
        if (!MQTTSupport.getInstance().isConnected()) {
            ToastUtils.showToast(this, R.string.network_error);
            return;
        }
        Intent i = new Intent(this, clazz);
        i.putExtra(AppConstants.EXTRA_KEY_DEVICE, mMokoDevice);
        i.putExtra("isWifi", true);
        startActivity(i);
    }

    private void onFilterLogicClick() {
        if (isWindowLocked()) return;
        BottomDialog dialog = new BottomDialog();
        dialog.setDatas(new ArrayList<>(Arrays.asList(mValues)), mSelected);
        dialog.setListener(value -> {
            mSelected = value;
            mBind.tvFilterLogic.setText(mValues[value]);
        });
        dialog.show(getSupportFragmentManager());
    }

    public void onSave(View view) {
        if (isWindowLocked()) return;
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            finish();
        }, TIME_OUT);
        setFilterLogic();
    }

    public void onBack(View view) {
        finish();
    }

    private void getFilterLogic() {
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            finish();
        }, TIME_OUT);
        showLoadingProgressDialog();
        int msgId = MQTTConstants.READ_MSG_ID_WIFI_LOGIC;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private void setFilterLogic() {
        int msgId = MQTTConstants.CONFIG_MSG_ID_WIFI_LOGIC;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("relation", mSelected);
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
        if (msg_id == MQTTConstants.READ_MSG_ID_WIFI_LOGIC) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            mSelected = result.data.get("relation").getAsInt();
            mBind.tvFilterLogic.setText(mValues[mSelected]);
            getWifiFilterRssi();
        } else if (msg_id == MQTTConstants.READ_MSG_ID_WIFI_FILTER_RSSI) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            int rssi = result.data.get("rssi").getAsInt();
            int progress = rssi + 100;
            mBind.sbRssiFilter.setProgress(progress);
            mBind.tvRssiFilterTips.setText(getString(R.string.ble_fix_filter, rssi));
        } else if (msg_id == MQTTConstants.CONFIG_MSG_ID_WIFI_LOGIC) {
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
}
