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

package com.livetv.tv.search;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.support.annotation.Nullable;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.EditText;
import java.util.List;

/**
 * The microphone of a search screen (the channel search, or the search of the movies and series).
 * The speech recognizer runs inside the screen: opening the system's voice screen would pause it.
 * The words appear in the text field as they are said; the circle behind the microphone breathes
 * while listening and grows with the voice.
 */
public final class VoiceSearch {
    private static final String SHARED_PREF = "livetv_search";
    /** Set when the user refused the microphone: the search starts with the keyboard then. */
    private static final String PREF_KEY_VOICE_DENIED = "voice_denied";
    /** The microphone stays open at least this long. */
    private static final long VOICE_MINIMUM_LENGTH_MS = 5000;
    /** Silence that ends the sentence. */
    private static final long VOICE_SILENCE_MS = 3500;
    /**
     * Recognizers may ignore the two values above and give up early: until this long has passed
     * without hearing a word, listening starts again.
     */
    private static final long VOICE_WAIT_FOR_SPEECH_MS = 12000;
    /** Voice levels reported by the recognizer, in dB, for the smallest and largest circle. */
    private static final float VOICE_QUIET_DB = 0f;
    private static final float VOICE_LOUD_DB = 10f;
    private static final long VOICE_PULSE_PERIOD_MS = 1400;

    /** Receives what was heard. */
    public interface Listener {
        /** The words said, once the sentence ended. */
        void onVoiceResult(String text);

        /**
         * Listening ended without words: nothing was understood, or the recognizer failed
         * ({@code notUnderstood} false).
         */
        void onVoiceError(boolean notUnderstood);

        /**
         * The microphone starts or stops listening, once for a whole sentence however many times
         * the recognizer is started again meanwhile.
         */
        void onListeningChanged(boolean listening);
    }

    private final Context mContext;
    private final View mVoiceView;
    private final View mVoicePulseView;
    private final EditText mQueryView;
    private final Listener mListener;
    @Nullable private ValueAnimator mVoicePulseAnimator;
    /** How loud the voice is now, from 0 to 1, and the value shown, which follows it smoothly. */
    private float mVoiceTargetLevel;
    private float mVoiceLevel;
    @Nullable private SpeechRecognizer mSpeechRecognizer;
    private boolean mListening;
    /** What the recognizer understood so far, used if it ends without a final result. */
    @Nullable private String mLastPartialResult;
    private long mVoiceWaitEndMs;
    private final Runnable mListenAgainRunnable =
            () -> {
                if (mSpeechRecognizer != null) {
                    mSpeechRecognizer.cancel();
                    listen();
                }
            };

    public VoiceSearch(
            Context context,
            View voiceView,
            View voicePulseView,
            EditText queryView,
            Listener listener) {
        mContext = context;
        mVoiceView = voiceView;
        mVoicePulseView = voicePulseView;
        mQueryView = queryView;
        mListener = listener;
    }

    public static boolean isAvailable(Context context) {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    public static boolean hasPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Whether the user refused the microphone, so a search should start with the keyboard. */
    public static boolean isRefused(Context context) {
        return !hasPermission(context) && getPrefs(context).getBoolean(PREF_KEY_VOICE_DENIED, false);
    }

    /** Remembers the answer to the microphone permission. */
    public static void setRefused(Context context, boolean refused) {
        getPrefs(context).edit().putBoolean(PREF_KEY_VOICE_DENIED, refused).apply();
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(SHARED_PREF, Context.MODE_PRIVATE);
    }

    public boolean isListening() {
        return mListening;
    }

    /** Starts listening. The microphone permission must be granted. */
    public void start() {
        if (mSpeechRecognizer == null) {
            mSpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(mContext);
            mSpeechRecognizer.setRecognitionListener(mRecognitionListener);
        }
        mVoiceWaitEndMs = SystemClock.elapsedRealtime() + VOICE_WAIT_FOR_SPEECH_MS;
        mLastPartialResult = null;
        setListening(true);
        listen();
    }

    /** Stops listening; what was heard so far stays in the text field. */
    public void stop() {
        mVoiceView.removeCallbacks(mListenAgainRunnable);
        if (mSpeechRecognizer != null) {
            mSpeechRecognizer.cancel();
        }
        setListening(false);
    }

    /** Stops listening and frees the recognizer, when the screen is left. */
    public void release() {
        mVoiceView.removeCallbacks(mListenAgainRunnable);
        if (mSpeechRecognizer != null) {
            mSpeechRecognizer.destroy();
            mSpeechRecognizer = null;
        }
        setListening(false);
    }

    private void listen() {
        Intent intent =
                new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        // By default it stops at the first short pause, before "canal ... dos"
                        // is said: wait longer for the end of the sentence.
                        .putExtra(
                                RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                                VOICE_MINIMUM_LENGTH_MS)
                        .putExtra(
                                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                                VOICE_SILENCE_MS)
                        .putExtra(
                                RecognizerIntent
                                        .EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                                VOICE_SILENCE_MS);
        mSpeechRecognizer.startListening(intent);
    }

    /** Listens again if no word has been heard yet and there is still time to wait for one. */
    private boolean listenAgainIfNothingHeard() {
        if (mSpeechRecognizer == null
                || mLastPartialResult != null
                || SystemClock.elapsedRealtime() >= mVoiceWaitEndMs) {
            return false;
        }
        // Not from inside the callback of the recognizer, which has not finished yet.
        mVoiceView.post(mListenAgainRunnable);
        return true;
    }

    private void setListening(boolean listening) {
        boolean changed = mListening != listening;
        mListening = listening;
        if (changed) {
            mListener.onListeningChanged(listening);
        }
        mVoiceView.setActivated(listening);
        if (listening) {
            startVoicePulse();
        } else {
            stopVoicePulse();
        }
    }

    /**
     * The circle behind the microphone breathes while listening and grows with the voice. The
     * breathing shows it is listening also with recognizers that do not report the voice level.
     */
    private void startVoicePulse() {
        if (mVoicePulseAnimator != null) {
            return;
        }
        mVoiceTargetLevel = 0;
        mVoiceLevel = 0;
        mVoicePulseView.setVisibility(View.VISIBLE);
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(VOICE_PULSE_PERIOD_MS);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(
                animation -> {
                    float breath =
                            (1 - (float) Math.cos(2 * Math.PI * animation.getAnimatedFraction()))
                                    / 2;
                    mVoiceTargetLevel *= 0.96f;
                    mVoiceLevel += (mVoiceTargetLevel - mVoiceLevel) * 0.3f;
                    float scale = 1.1f + 0.1f * breath + 0.6f * mVoiceLevel;
                    mVoicePulseView.setScaleX(scale);
                    mVoicePulseView.setScaleY(scale);
                });
        animator.start();
        mVoicePulseAnimator = animator;
    }

    private void stopVoicePulse() {
        if (mVoicePulseAnimator != null) {
            mVoicePulseAnimator.cancel();
            mVoicePulseAnimator = null;
        }
        mVoicePulseView.setVisibility(View.GONE);
    }

    private final RecognitionListener mRecognitionListener =
            new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {}

                @Override
                public void onBeginningOfSpeech() {}

                @Override
                public void onRmsChanged(float rmsdB) {
                    float level = (rmsdB - VOICE_QUIET_DB) / (VOICE_LOUD_DB - VOICE_QUIET_DB);
                    mVoiceTargetLevel =
                            Math.max(mVoiceTargetLevel, Math.max(0f, Math.min(1f, level)));
                }

                @Override
                public void onBufferReceived(byte[] buffer) {}

                @Override
                public void onEndOfSpeech() {}

                @Override
                public void onError(int error) {
                    boolean nothingUnderstood =
                            error == SpeechRecognizer.ERROR_NO_MATCH
                                    || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
                    if (nothingUnderstood && listenAgainIfNothingHeard()) {
                        return;
                    }
                    setListening(false);
                    // It sometimes ends with "no match" after understanding part of the words.
                    if (nothingUnderstood && mLastPartialResult != null) {
                        mListener.onVoiceResult(mLastPartialResult);
                        return;
                    }
                    mListener.onVoiceError(nothingUnderstood);
                }

                @Override
                public void onResults(Bundle results) {
                    List<String> texts =
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (texts == null || texts.isEmpty() || texts.get(0).trim().isEmpty()) {
                        if (listenAgainIfNothingHeard()) {
                            return;
                        }
                        setListening(false);
                        mListener.onVoiceError(true);
                        return;
                    }
                    setListening(false);
                    mListener.onVoiceResult(texts.get(0));
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    List<String> texts =
                            partialResults.getStringArrayList(
                                    SpeechRecognizer.RESULTS_RECOGNITION);
                    if (texts != null && !texts.isEmpty() && !texts.get(0).trim().isEmpty()) {
                        mLastPartialResult = texts.get(0);
                        // New words were heard, also if the recognizer reports no voice level.
                        mVoiceTargetLevel = 1f;
                        // The text field shows the words as they are said; its results follow.
                        mQueryView.setText(texts.get(0));
                        mQueryView.setSelection(mQueryView.length());
                    }
                }

                @Override
                public void onEvent(int eventType, Bundle params) {}
            };
}
