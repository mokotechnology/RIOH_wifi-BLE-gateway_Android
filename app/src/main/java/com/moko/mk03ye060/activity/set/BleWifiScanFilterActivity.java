package com.moko.mk03ye060.activity.set;

import android.text.InputFilter;
import android.text.TextUtils;
import android.view.View;
import android.widget.CheckBox;
import android.widget.SeekBar;

import com.moko.ble.lib.MokoConstants;
import com.moko.ble.lib.event.ConnectStatusEvent;
import com.moko.ble.lib.event.OrderTaskResponseEvent;
import com.moko.ble.lib.task.OrderTask;
import com.moko.ble.lib.task.OrderTaskResponse;
import com.moko.ble.lib.utils.MokoUtils;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityBleWifiScanFilterBinding;
import com.moko.mk03ye060.utils.ToastUtils;
import com.moko.support.mk03ye060.MokoSupport;
import com.moko.support.mk03ye060.OrderTaskAssembler;
import com.moko.support.mk03ye060.entity.OrderCHAR;
import com.moko.support.mk03ye060.entity.ParamsKeyEnum;
import com.moko.support.mk03ye060.entity.ParamsLongKeyEnum;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * @author: jun.liu
 * @date: 2025/10/17 11:57
 * @des:
 */
public class BleWifiScanFilterActivity extends BaseActivity<ActivityBleWifiScanFilterBinding> implements SeekBar.OnSeekBarChangeListener {
    private final String FILTER_ASCII = "[ -~]*";
    private boolean mSavedParamsError;
    private final List<String> filterMacAddress = new ArrayList<>();
    private final ArrayList<String> filterSSid = new ArrayList<>();

    @Override
    protected ActivityBleWifiScanFilterBinding getViewBinding() {
        return ActivityBleWifiScanFilterBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate() {
        InputFilter filter = (source, start, end, dest, dstart, dend) -> {
            if (!(source + "").matches(FILTER_ASCII)) {
                return "";
            }
            return null;
        };
        mBind.etSsidName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32), filter});
        showLoadingProgressDialog();
        List<OrderTask> orderTasks = new ArrayList<>(5);
        orderTasks.add(OrderTaskAssembler.getWifiFilterRSSI());
        orderTasks.add(OrderTaskAssembler.getWifiFilterMacRules());
        orderTasks.add(OrderTaskAssembler.getWifiFilterSSid());
        orderTasks.add(OrderTaskAssembler.getWifiFilterChannelDwellTime());
        orderTasks.add(OrderTaskAssembler.getWifiFilterChannel());
        MokoSupport.getInstance().sendOrder(orderTasks.toArray(new OrderTask[0]));
        mBind.sbRssiFilter.setOnSeekBarChangeListener(this);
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
                    int header = value[0] & 0xFF;// 0xED or 0xEE
                    int flag = value[1] & 0xFF;// read or write
                    int cmd = value[2] & 0xFF;
                    if (header == 0xEE) {
                        ParamsLongKeyEnum configKeyEnum = ParamsLongKeyEnum.fromParamKey(cmd);
                        if (configKeyEnum == null) {
                            return;
                        }
                        if (flag == 0x01) {
                            // write
                            int result = value[4] & 0xFF;
                            if (configKeyEnum == ParamsLongKeyEnum.KEY_WIFI_FILTER_SSID) {
                                if (result != 1) {
                                    mSavedParamsError = true;
                                }
                            }
                        } else if (flag == 0x00) {
                            int length = MokoUtils.toInt(Arrays.copyOfRange(value, 3, 5));
                            // read
                            if (configKeyEnum == ParamsLongKeyEnum.KEY_WIFI_FILTER_SSID) {
                                if (length > 0) {
                                    filterSSid.clear();
                                    byte[] advNameBytes = Arrays.copyOfRange(value, 5, 5 + length);
                                    for (int i = 0, l = advNameBytes.length; i < l; ) {
                                        int advNameLength = advNameBytes[i] & 0xFF;
                                        i++;
                                        filterSSid.add(new String(Arrays.copyOfRange(advNameBytes, i, i + advNameLength)));
                                        i += advNameLength;
                                    }
                                    mBind.etSsidName.setText(filterSSid.get(0));
                                    mBind.etSsidName.setSelection(mBind.etSsidName.getText().length());
                                }
                            }
                        }
                    } else if (header == 0xED) {
                        ParamsKeyEnum configKeyEnum = ParamsKeyEnum.fromParamKey(cmd);
                        if (configKeyEnum == null) {
                            return;
                        }
                        int length = value[3] & 0xFF;
                        if (flag == 0x01) {
                            // write
                            int result = value[4] & 0xFF;
                            switch (configKeyEnum) {
                                case KEY_WIFI_FILTER_MAC_RULES:
                                case KEY_WIFI_FILTER_CHANNEL:
                                case KEY_WIFI_FILTER_CHANNEL_DWELL_TIME:
                                    if (result != 1) mSavedParamsError = true;
                                    break;
                                case KEY_WIFI_FILTER_RSSI:
                                    if (result != 1) mSavedParamsError = true;
                                    ToastUtils.showToast(this, mSavedParamsError ? "Setup failed！" : "Setup succeed！");
                                    break;
                            }
                        } else if (flag == 0x00) {
                            if (length == 0) return;
                            // read
                            switch (configKeyEnum) {
                                case KEY_WIFI_FILTER_RSSI:
                                    final int rssi = value[4];
                                    int progress = rssi + 100;
                                    mBind.sbRssiFilter.setProgress(progress);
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
                                    //只显示一条数据
                                    mBind.etMacAddress.setText(filterMacAddress.get(0));
                                    mBind.etMacAddress.setSelection(mBind.etMacAddress.getText().length());
                                    break;
                                case KEY_WIFI_FILTER_CHANNEL_DWELL_TIME:
                                    int time = MokoUtils.toInt(Arrays.copyOfRange(value, 4, value.length));
                                    mBind.etDwellTime.setText(String.valueOf(time));
                                    mBind.etDwellTime.setSelection(mBind.etDwellTime.getText().length());
                                    break;

                                case KEY_WIFI_FILTER_CHANNEL:
                                    String hex = MokoUtils.bytesToHexString(Arrays.copyOfRange(value, 4, value.length));
                                    long channel = Long.parseLong(hex, 16);
                                    mBind.cbCh1.setChecked((channel & 0x01) == 1);
                                    mBind.cbCh2.setChecked((channel >> 1 & 0x01) == 1);
                                    mBind.cbCh3.setChecked((channel >> 2 & 0x01) == 1);
                                    mBind.cbCh4.setChecked((channel >> 3 & 0x01) == 1);
                                    mBind.cbCh5.setChecked((channel >> 4 & 0x01) == 1);
                                    mBind.cbCh6.setChecked((channel >> 5 & 0x01) == 1);
                                    mBind.cbCh7.setChecked((channel >> 6 & 0x01) == 1);
                                    mBind.cbCh8.setChecked((channel >> 7 & 0x01) == 1);
                                    mBind.cbCh9.setChecked((channel >> 8 & 0x01) == 1);
                                    mBind.cbCh10.setChecked((channel >> 9 & 0x01) == 1);
                                    mBind.cbCh11.setChecked((channel >> 10 & 0x01) == 1);
                                    mBind.cbCh12.setChecked((channel >> 11 & 0x01) == 1);
                                    mBind.cbCh13.setChecked((channel >> 12 & 0x01) == 1);
                                    mBind.cbCh14.setChecked((channel >> 13 & 0x01) == 1);

                                    mBind.cbCh36.setChecked((channel >> 14 & 0x01) == 1);
                                    mBind.cbCh40.setChecked((channel >> 15 & 0x01) == 1);
                                    mBind.cbCh44.setChecked((channel >> 16 & 0x01) == 1);
                                    mBind.cbCh48.setChecked((channel >> 17 & 0x01) == 1);
                                    mBind.cbCh52.setChecked((channel >> 18 & 0x01) == 1);
                                    mBind.cbCh56.setChecked((channel >> 19 & 0x01) == 1);
                                    mBind.cbCh60.setChecked((channel >> 20 & 0x01) == 1);
                                    mBind.cbCh64.setChecked((channel >> 21 & 0x01) == 1);

                                    mBind.cbCh100.setChecked((channel >> 22 & 0x01) == 1);
                                    mBind.cbCh104.setChecked((channel >> 23 & 0x01) == 1);
                                    mBind.cbCh108.setChecked((channel >> 24 & 0x01) == 1);
                                    mBind.cbCh112.setChecked((channel >> 25 & 0x01) == 1);
                                    mBind.cbCh116.setChecked((channel >> 26 & 0x01) == 1);
                                    mBind.cbCh120.setChecked((channel >> 27 & 0x01) == 1);
                                    mBind.cbCh124.setChecked((channel >> 28 & 0x01) == 1);
                                    mBind.cbCh128.setChecked((channel >> 29 & 0x01) == 1);
                                    mBind.cbCh132.setChecked((channel >> 30 & 0x01) == 1);
                                    mBind.cbCh136.setChecked((channel >> 31 & 0x01) == 1);
                                    mBind.cbCh140.setChecked((channel >> 32 & 0x01) == 1);
                                    mBind.cbCh144.setChecked((channel >> 33 & 0x01) == 1);
                                    mBind.cbCh149.setChecked((channel >> 34 & 0x01) == 1);
                                    mBind.cbCh153.setChecked((channel >> 35 & 0x01) == 1);
                                    mBind.cbCh157.setChecked((channel >> 36 & 0x01) == 1);
                                    mBind.cbCh161.setChecked((channel >> 37 & 0x01) == 1);
                                    mBind.cbCh165.setChecked((channel >> 38 & 0x01) == 1);
                                    break;
                            }
                        }
                    }
                }
            }
        }
    }

    @Override
    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        int rssi = progress - 100;
        mBind.tvRssiFilterValue.setText(String.format(Locale.getDefault(), "%ddBm", rssi));
    }

    @Override
    public void onStartTrackingTouch(SeekBar seekBar) {

    }

    @Override
    public void onStopTrackingTouch(SeekBar seekBar) {

    }

    public void onBack(View view) {
        finish();
    }

    public void onSave(View view) {
        if (isWindowLocked()) return;
        if (isParaError()) {
            ToastUtils.showToast(this, "para error");
            return;
        }
        int rssi = mBind.sbRssiFilter.getProgress() - 100;
        showLoadingProgressDialog();
        mSavedParamsError = false;
        List<OrderTask> orderTasks = new ArrayList<>(5);
        if (TextUtils.isEmpty(mBind.etSsidName.getText())) {
            orderTasks.add(OrderTaskAssembler.setWifiFilterSSid(null));
        } else {
            List<String> list = new ArrayList<>(1);
            list.add(mBind.etSsidName.getText().toString());
            orderTasks.add(OrderTaskAssembler.setWifiFilterSSid(list));
        }
        if (TextUtils.isEmpty(mBind.etMacAddress.getText())) {
            orderTasks.add(OrderTaskAssembler.setWifiFilterMacRules(null));
        } else {
            List<String> list = new ArrayList<>(1);
            list.add(mBind.etMacAddress.getText().toString());
            orderTasks.add(OrderTaskAssembler.setWifiFilterMacRules(list));
        }
        StringBuilder builder = new StringBuilder();
        builder.append(getBinary(mBind.cbCh165)).append(getBinary(mBind.cbCh161)).append(getBinary(mBind.cbCh157)).append(getBinary(mBind.cbCh153)).
                append(getBinary(mBind.cbCh149)).append(getBinary(mBind.cbCh144)).append(getBinary(mBind.cbCh140)).append(getBinary(mBind.cbCh136)).
                append(getBinary(mBind.cbCh132)).append(getBinary(mBind.cbCh128)).append(getBinary(mBind.cbCh124)).append(getBinary(mBind.cbCh120)).
                append(getBinary(mBind.cbCh116)).append(getBinary(mBind.cbCh112)).append(getBinary(mBind.cbCh108)).append(getBinary(mBind.cbCh104)).
                append(getBinary(mBind.cbCh100)).append(getBinary(mBind.cbCh64)).append(getBinary(mBind.cbCh60)).append(getBinary(mBind.cbCh56)).
                append(getBinary(mBind.cbCh52)).append(getBinary(mBind.cbCh48)).append(getBinary(mBind.cbCh44)).append(getBinary(mBind.cbCh40)).
                append(getBinary(mBind.cbCh36)).append(getBinary(mBind.cbCh14)).append(getBinary(mBind.cbCh13)).append(getBinary(mBind.cbCh12)).
                append(getBinary(mBind.cbCh11)).append(getBinary(mBind.cbCh10)).append(getBinary(mBind.cbCh9)).append(getBinary(mBind.cbCh8)).
                append(getBinary(mBind.cbCh7)).append(getBinary(mBind.cbCh6)).append(getBinary(mBind.cbCh5)).append(getBinary(mBind.cbCh4)).
                append(getBinary(mBind.cbCh3)).append(getBinary(mBind.cbCh2)).append(getBinary(mBind.cbCh1));
        orderTasks.add(OrderTaskAssembler.setWifiFilterChannel(Long.parseLong(builder.toString(), 2)));
        orderTasks.add(OrderTaskAssembler.setWifiChannelDwellTime(Integer.parseInt(mBind.etDwellTime.getText().toString())));
        orderTasks.add(OrderTaskAssembler.setWifiFilterRSSI(rssi));
        MokoSupport.getInstance().sendOrder(orderTasks.toArray(new OrderTask[]{}));
    }

    private boolean isParaError() {
        if (!TextUtils.isEmpty(mBind.etMacAddress.getText())) {
            String mac = mBind.etMacAddress.getText().toString();
            if (mac.length() % 2 != 0) return true;
        }
        if (TextUtils.isEmpty(mBind.etDwellTime.getText())) return true;
        int time = Integer.parseInt(mBind.etDwellTime.getText().toString());
        return time < 100 || time > 10000;
    }

    private String getBinary(CheckBox checkBox) {
        if (checkBox.isChecked()) return "1";
        return "0";
    }
}
