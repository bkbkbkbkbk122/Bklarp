package com.baryal.invention;

interface IShellService {
    // Reserved by Shizuku for shutting the user service down.
    void destroy() = 16777114;

    String exec(String command) = 1;
}
