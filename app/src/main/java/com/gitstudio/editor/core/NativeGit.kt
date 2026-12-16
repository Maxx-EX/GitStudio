package com.gitstudio.editor.core

/**
 * JNI 绑定。所有实现都在 src/main/cpp/src/jni_bridge.c。
 * 约定：返回 String 的接口失败时返回 null，详细原因用 [lastError] 取。
 */
object NativeGit {

    init {
        System.loadLibrary("gitcore")
    }

    external fun init(path: String): Int
    external fun lastError(): String

    external fun status(repo: String): String?
    external fun log(repo: String, rev: String, limit: Int): String?

    external fun stage(repo: String, file: String): Int
    external fun unstage(repo: String, file: String): Int
    external fun discard(repo: String, file: String): Int

    external fun commit(repo: String, message: String, author: String, email: String, amend: Boolean): String?

    external fun diff(repo: String, file: String, staged: Boolean): String?

    external fun branches(repo: String): String?
    external fun createBranch(repo: String, name: String, from: String?): Int
    external fun deleteBranch(repo: String, name: String): Int
    external fun checkout(repo: String, rev: String): Int

    external fun head(repo: String): String?
    external fun resolve(repo: String, rev: String): String?
    external fun writeRef(repo: String, name: String, shaHex: String): Int

    external fun readFile(repo: String, rev: String, file: String): String?
    external fun writeFile(repo: String, file: String, content: String): Int
    external fun listFiles(repo: String, subdir: String?): String?
    external fun fileHistory(repo: String, file: String, limit: Int): String?

    external fun tag(repo: String, name: String, message: String?): String?
    external fun stash(repo: String, message: String?): String?
    external fun stashPop(repo: String): String?
    external fun commitCount(repo: String): Int

    // ---- smart-http 协议（TLS 由 OkHttp 完成）----
    external fun buildPushRequest(
        repo: String,
        localRev: String,
        remoteShaHex: String?,
        refName: String
    ): ByteArray?

    external fun buildFetchRequest(wantHex: String, haveHex: String?): ByteArray?
    external fun parseRefs(body: ByteArray): String?
    external fun parseReport(body: ByteArray, refName: String?): String?

    /** 从 info/refs 响应里取某个引用的 sha；远端没有返回空串 */
    external fun refSha(body: ByteArray, refName: String?): String?

    /** 推后确认：返回空串=远端确实指向刚推的 sha */
    external fun confirmPush(body: ByteArray, refName: String?, expect: String?): String?
    external fun unpackPack(repo: String, pack: ByteArray): Int
}