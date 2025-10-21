package com.moko.mk03ye060.activity;

import static com.moko.mk03ye060.AppConstants.TIME_OUT;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.moko.mk03ye060.AppConstants;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityScanChannelBinding;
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
import java.util.List;

/**
 * @author: jun.liu
 * @date: 2025/10/20 9:39
 * @des:
 */
public class ScanChannelActivity extends BaseActivity<ActivityScanChannelBinding> {
    private MokoDevice mMokoDevice;
    private MQTTConfig appMqttConfig;
    private String mAppTopic;
    public Handler mHandler;
    private final List<Integer> channelValues = new ArrayList<>();

    @Override
    protected ActivityScanChannelBinding getViewBinding() {
        return ActivityScanChannelBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate() {
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        String mqttConfigAppStr = SPUtiles.getStringValue(this, AppConstants.SP_KEY_MQTT_CONFIG_APP, "");
        appMqttConfig = new Gson().fromJson(mqttConfigAppStr, MQTTConfig.class);
        mAppTopic = TextUtils.isEmpty(appMqttConfig.topicPublish) ? mMokoDevice.topicSubscribe : appMqttConfig.topicPublish;
        mHandler = new Handler(Looper.getMainLooper());
        getScanChannel();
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
        if (msg_id == MQTTConstants.READ_MSG_ID_SCAN_CHANNEL) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            JsonArray jsonArray = result.data.getAsJsonArray("scan_channel");
            if (null == jsonArray || jsonArray.isEmpty()) return;
            for (JsonElement element : jsonArray) {
                channelValues.add(element.getAsInt());
            }
            changeChannelStatus();
        } else if (msg_id == MQTTConstants.CONFIG_MSG_ID_SCAN_CHANNEL) {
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

    private void changeChannelStatus() {
        for (Integer channel : channelValues) {
            switch (channel) {
                case 1 -> mBind.cbCh1.setChecked(true);
                case 2 -> mBind.cbCh2.setChecked(true);
                case 3 -> mBind.cbCh3.setChecked(true);
                case 4 -> mBind.cbCh4.setChecked(true);
                case 5 -> mBind.cbCh5.setChecked(true);
                case 6 -> mBind.cbCh6.setChecked(true);
                case 7 -> mBind.cbCh7.setChecked(true);
                case 8 -> mBind.cbCh8.setChecked(true);
                case 9 -> mBind.cbCh9.setChecked(true);
                case 10 -> mBind.cbCh10.setChecked(true);
                case 11 -> mBind.cbCh11.setChecked(true);
                case 12 -> mBind.cbCh12.setChecked(true);
                case 13 -> mBind.cbCh13.setChecked(true);
                case 14 -> mBind.cbCh14.setChecked(true);
                case 36 -> mBind.cbCh36.setChecked(true);
                case 40 -> mBind.cbCh40.setChecked(true);
                case 44 -> mBind.cbCh44.setChecked(true);
                case 48 -> mBind.cbCh48.setChecked(true);
                case 52 -> mBind.cbCh52.setChecked(true);
                case 56 -> mBind.cbCh56.setChecked(true);
                case 60 -> mBind.cbCh60.setChecked(true);
                case 64 -> mBind.cbCh64.setChecked(true);
                case 100 -> mBind.cbCh100.setChecked(true);
                case 104 -> mBind.cbCh104.setChecked(true);
                case 108 -> mBind.cbCh108.setChecked(true);
                case 112 -> mBind.cbCh112.setChecked(true);
                case 116 -> mBind.cbCh116.setChecked(true);
                case 120 -> mBind.cbCh120.setChecked(true);
                case 124 -> mBind.cbCh124.setChecked(true);
                case 128 -> mBind.cbCh128.setChecked(true);
                case 132 -> mBind.cbCh132.setChecked(true);
                case 136 -> mBind.cbCh136.setChecked(true);
                case 140 -> mBind.cbCh140.setChecked(true);
                case 144 -> mBind.cbCh144.setChecked(true);
                case 149 -> mBind.cbCh149.setChecked(true);
                case 153 -> mBind.cbCh153.setChecked(true);
                case 157 -> mBind.cbCh157.setChecked(true);
                case 161 -> mBind.cbCh161.setChecked(true);
                case 165 -> mBind.cbCh165.setChecked(true);
            }
        }
    }

    private void getScanChannel() {
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            finish();
        }, TIME_OUT);
        showLoadingProgressDialog();
        int msgId = MQTTConstants.READ_MSG_ID_SCAN_CHANNEL;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onDeviceOnlineEvent(DeviceOnlineEvent event) {
        super.offline(event, mMokoDevice.mac);
    }

    public void onBack(View view) {
        finish();
    }

    public void onSave(View view) {
        if (isWindowLocked()) return;
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            ToastUtils.showToast(this, "Set up failed");
        }, TIME_OUT);
        setScanChannel();
    }

    private void setScanChannel() {
        showLoadingProgressDialog();
        int msgId = MQTTConstants.CONFIG_MSG_ID_SCAN_CHANNEL;
        JsonObject jsonObject = new JsonObject();
        JsonArray jsonArray = new JsonArray();
        List<Integer> list = getChannelValues();
        if (!list.isEmpty()) {
            for (Integer channel : list)
                jsonArray.add(channel);
        }
        jsonObject.add("scan_channel", jsonArray);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private List<Integer> getChannelValues() {
        List<Integer> list = new ArrayList<>();
        if (mBind.cbCh1.isChecked()) list.add(1);
        if (mBind.cbCh2.isChecked()) list.add(2);
        if (mBind.cbCh3.isChecked()) list.add(3);
        if (mBind.cbCh4.isChecked()) list.add(4);
        if (mBind.cbCh5.isChecked()) list.add(5);
        if (mBind.cbCh6.isChecked()) list.add(6);
        if (mBind.cbCh7.isChecked()) list.add(7);
        if (mBind.cbCh8.isChecked()) list.add(8);
        if (mBind.cbCh9.isChecked()) list.add(9);
        if (mBind.cbCh10.isChecked()) list.add(10);
        if (mBind.cbCh11.isChecked()) list.add(11);
        if (mBind.cbCh12.isChecked()) list.add(12);
        if (mBind.cbCh13.isChecked()) list.add(13);
        if (mBind.cbCh14.isChecked()) list.add(14);
        if (mBind.cbCh36.isChecked()) list.add(36);
        if (mBind.cbCh40.isChecked()) list.add(40);
        if (mBind.cbCh44.isChecked()) list.add(44);
        if (mBind.cbCh48.isChecked()) list.add(48);
        if (mBind.cbCh52.isChecked()) list.add(52);
        if (mBind.cbCh56.isChecked()) list.add(56);
        if (mBind.cbCh60.isChecked()) list.add(60);
        if (mBind.cbCh64.isChecked()) list.add(64);
        if (mBind.cbCh100.isChecked()) list.add(100);
        if (mBind.cbCh104.isChecked()) list.add(104);
        if (mBind.cbCh108.isChecked()) list.add(108);
        if (mBind.cbCh112.isChecked()) list.add(112);
        if (mBind.cbCh116.isChecked()) list.add(116);
        if (mBind.cbCh120.isChecked()) list.add(120);
        if (mBind.cbCh124.isChecked()) list.add(124);
        if (mBind.cbCh128.isChecked()) list.add(128);
        if (mBind.cbCh132.isChecked()) list.add(132);
        if (mBind.cbCh136.isChecked()) list.add(136);
        if (mBind.cbCh140.isChecked()) list.add(140);
        if (mBind.cbCh144.isChecked()) list.add(144);
        if (mBind.cbCh149.isChecked()) list.add(149);
        if (mBind.cbCh153.isChecked()) list.add(153);
        if (mBind.cbCh157.isChecked()) list.add(157);
        if (mBind.cbCh161.isChecked()) list.add(161);
        if (mBind.cbCh165.isChecked()) list.add(165);
        return list;
    }
}
