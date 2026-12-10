package com.arkiv.player.resolver.contract;

oneway interface IExternalResolverCallback {
    void onProgress(int percent, String message);
    void onResult(String resultJson);
    void onError(String code, String message);
}
