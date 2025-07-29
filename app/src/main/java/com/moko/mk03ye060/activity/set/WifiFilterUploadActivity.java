package com.moko.mk03ye060.activity.set;

import android.annotation.SuppressLint;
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
import com.moko.mk03ye060.activity.WifiScanFilterActivity;
import com.moko.mk03ye060.adapter.WifiFilterUploadAdapter;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityWifiFilterUploadBinding;
import com.moko.mk03ye060.entity.MQTTConfig;
import com.moko.mk03ye060.entity.MokoDevice;
import com.moko.mk03ye060.entity.WifiFilterUploadBean;
import com.moko.mk03ye060.utils.SPUtiles;
import com.moko.mk03ye060.utils.ToastUtils;
import com.moko.support.mk03ye060.MQTTConstants;
import com.moko.support.mk03ye060.MQTTSupport;
import com.moko.support.mk03ye060.entity.MsgNotify;
import com.moko.support.mk03ye060.entity.MsgReadResult;
import com.moko.support.mk03ye060.event.DeviceOnlineEvent;
import com.moko.support.mk03ye060.event.MQTTMessageArrivedEvent;

import org.eclipse.paho.client.mqttv3.MqttException;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * @author: jun.liu
 * @date: 2025/5/7 15:05
 * @des:
 */
public class WifiFilterUploadActivity extends BaseActivity<ActivityWifiFilterUploadBinding> {
    private MokoDevice mMokoDevice;
    private MQTTConfig appMqttConfig;
    private String mAppTopic;
    public Handler mHandler;
    private final WifiFilterUploadAdapter adapter = new WifiFilterUploadAdapter();
    private final List<WifiFilterUploadBean.WifiData> data = new LinkedList<>();
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    @Override
    protected ActivityWifiFilterUploadBinding getViewBinding() {
        return ActivityWifiFilterUploadBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate() {
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        String mqttConfigAppStr = SPUtiles.getStringValue(this, AppConstants.SP_KEY_MQTT_CONFIG_APP, "");
        appMqttConfig = new Gson().fromJson(mqttConfigAppStr, MQTTConfig.class);
        mAppTopic = TextUtils.isEmpty(appMqttConfig.topicPublish) ? mMokoDevice.topicSubscribe : appMqttConfig.topicPublish;
        mHandler = new Handler(Looper.getMainLooper());
        assert null != mMokoDevice;
        mBind.tvTitle.setText(mMokoDevice.name);
        adapter.openLoadAnimation();
        mBind.rvList.setAdapter(adapter);
        mBind.tvWifiDataFilter.setOnClickListener(v -> {
            if (isWindowLocked()) return;
            if (!MQTTSupport.getInstance().isConnected()) {
                ToastUtils.showToast(this, R.string.network_error);
                return;
            }
            Intent intent = new Intent(this, WifiScanFilterActivity.class);
            intent.putExtra(AppConstants.EXTRA_KEY_DEVICE, mMokoDevice);
            startActivity(intent);
        });
        //读取当前wifi扫描信道
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            finish();
        }, 10 * 1000);
        getWifiScanChannel();
    }

    private void getWifiScanChannel() {
        showLoadingProgressDialog();
        int msgId = MQTTConstants.READ_MSG_ID_WIFI_CHANNEL;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    public void onBack(View view) {
        finish();
    }

    @SuppressLint("SetTextI18n")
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
        if (msg_id == MQTTConstants.NOTIFY_MSG_ID_WIFI_FILTER_UPLOAD) {
            Type type = new TypeToken<MsgNotify<WifiFilterUploadBean>>() {
            }.getType();
            MsgNotify<WifiFilterUploadBean> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            String lastTime = sdf.format(new Date(result.data.timestamp));
            data.addAll(0, result.data.wifi_data);
            mBind.tvUpdateTime.setText("Last update time：" + lastTime);
            mBind.tvTotal.setText("Total " + data.size() + " pieces of data");
            adapter.replaceData(data);
        } else if (msg_id == MQTTConstants.READ_MSG_ID_WIFI_CHANNEL) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            String channel = result.data.get("wifi_scan_channel").getAsString();
            mBind.tvUpdateTime.setText("Wifi scan channel: " + channel);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onDeviceOnlineEvent(DeviceOnlineEvent event) {
        super.offline(event, mMokoDevice.mac);
    }
}
