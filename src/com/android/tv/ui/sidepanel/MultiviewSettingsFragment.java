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

import com.android.tv.R;
import com.livetv.tv.multiview.MultiviewActivity;
import java.util.ArrayList;
import java.util.List;

/** The settings of the multiview: whether the app starts in it, and how many channels it shows. */
public class MultiviewSettingsFragment extends SideFragment {
    private static final String TRACKER_LABEL = "multiview settings";

    @Override
    protected String getTitle() {
        return getString(R.string.livetv_multiview);
    }

    @Override
    public String getTrackerLabel() {
        return TRACKER_LABEL;
    }

    @Override
    protected List<Item> getItemList() {
        List<Item> items = new ArrayList<>();
        // Open the app in the multiview.
        items.add(
                new SwitchItem(
                        getString(R.string.livetv_multiview_open_at_start),
                        getString(R.string.livetv_multiview_open_at_start),
                        getString(R.string.livetv_multiview_open_at_start_description)) {
                    @Override
                    protected void onUpdate() {
                        super.onUpdate();
                        setChecked(MultiviewActivity.isOpenAtStart(getContext()));
                    }

                    @Override
                    protected void onSelected() {
                        super.onSelected();
                        MultiviewActivity.setOpenAtStart(getContext(), isChecked());
                    }
                });
        // The most channels the multiview shows.
        items.add(
                new SubMenuItem(
                        getString(R.string.livetv_multiview_max_channels),
                        MultiviewChannelsFragment.getValueLabel(getContext()),
                        getMainActivity().getOverlayManager().getSideFragmentManager()) {
                    @Override
                    protected SideFragment getFragment() {
                        return new MultiviewChannelsFragment();
                    }
                });
        return items;
    }
}
