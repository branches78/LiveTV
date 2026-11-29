/*
 * Copyright (C) 2026 The LiveTV Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.tv.ui.sidepanel;

import android.content.Context;
import com.android.tv.R;
import com.livetv.tv.multiview.MultiviewActivity;
import java.util.ArrayList;
import java.util.List;

/**
 * Lets the user choose the most channels the multiview shows: as many as the IPTV provider and
 * the TV allow, or fewer, for a TV that does not play that many smoothly.
 */
public class MultiviewChannelsFragment extends SideFragment {
    private static final String TRACKER_LABEL = "multiview channels";

    /** The label of the setting's value, for the item that opens this screen. */
    public static String getValueLabel(Context context) {
        int max = MultiviewActivity.getMaxChannels(context);
        int automatic = MultiviewActivity.getAutomaticLayout(context);
        // A choice the provider or the TV no longer allows works as the automatic one.
        return max == MultiviewActivity.MAX_CHANNELS_AUTO || max >= automatic
                ? context.getString(R.string.livetv_multiview_max_channels_auto_value, automatic)
                : context.getString(R.string.livetv_multiview_layout, max);
    }

    @Override
    protected String getTitle() {
        return getString(R.string.livetv_multiview_max_channels);
    }

    @Override
    public String getTrackerLabel() {
        return TRACKER_LABEL;
    }

    @Override
    protected List<Item> getItemList() {
        List<Item> items = new ArrayList<>();
        int automatic = MultiviewActivity.getAutomaticLayout(getContext());
        items.add(
                new MaxItem(
                        MultiviewActivity.MAX_CHANNELS_AUTO,
                        getString(R.string.livetv_multiview_max_channels_auto),
                        getString(
                                R.string.livetv_multiview_max_channels_auto_description,
                                automatic)));
        // Fewer channels only: the provider or the TV would not play more.
        for (int max = 2; max < automatic; max++) {
            items.add(
                    new MaxItem(max, getString(R.string.livetv_multiview_layout, max), null));
        }
        return items;
    }

    private class MaxItem extends RadioButtonItem {
        private final int mMax;

        private MaxItem(int max, String title, String description) {
            super(title, description);
            mMax = max;
        }

        @Override
        protected void onUpdate() {
            super.onUpdate();
            int current = MultiviewActivity.getMaxChannels(getContext());
            // A choice the provider or the TV no longer allows works as the automatic one.
            if (current >= MultiviewActivity.getAutomaticLayout(getContext())) {
                current = MultiviewActivity.MAX_CHANNELS_AUTO;
            }
            setChecked(current == mMax);
        }

        @Override
        protected void onSelected() {
            super.onSelected();
            MultiviewActivity.setMaxChannels(getContext(), mMax);
            notifyItemsChanged();
        }
    }
}
