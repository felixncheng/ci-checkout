package com.tencent.bk.devops.git.core.service.helper

import com.tencent.bk.devops.atom.common.ArtifactoryType
import com.tencent.bk.devops.git.core.util.CompressUtil
import com.tencent.bk.devops.plugin.api.impl.ArtifactoryApi
import java.nio.file.Files
import org.slf4j.LoggerFactory

class TencentBkRepoHelper : IBkRepoHelper {

    companion object {
        private val logger = LoggerFactory.getLogger(TencentBkRepoHelper::class.java)
    }

    override fun downloadCacheRepo(cachePath: String, repositoryPath: String): Boolean {
        val tmpFile = Files.createTempDirectory("_checkout").toFile()
        try {
            // 1. 下载文件到临时目录
            val result = ArtifactoryApi().downloadArtifactoryFileToLocal(
                artifactoryType = ArtifactoryType.CUSTOM_DIR.name,
                path = cachePath,
                saveDir = tmpFile.absolutePath
            )
            // 2. 解压文件
            if (result.isNotOk() || result.data == null || result.data!!.isEmpty()) {
                return false
            }
            CompressUtil.deCompressTarGzip(sourcePath = result.data!!.first(), targetPath = repositoryPath)
            return true
        } catch (ignore: Throwable) {
            logger.error("download from cache repo failed:${ignore.message}")
            return false
        } finally {
            tmpFile.deleteRecursively()
        }
    }
}
