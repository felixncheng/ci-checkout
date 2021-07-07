package com.tencent.bk.devops.git.core

import com.tencent.bk.devops.atom.AtomContext
import com.tencent.bk.devops.atom.pojo.AtomBaseParam
import com.tencent.bk.devops.git.core.service.helper.IInputAdapter

/**
 * 目前这个工程没有任何业务逻辑，只是为了引入内部的java-atom-sdk包
 */
class TencentGitCheckoutRunner {
    fun <T : AtomBaseParam> run(inputAdapter: IInputAdapter, atomContext: AtomContext<T>) {
        GitCheckoutRunner().run(inputAdapter = inputAdapter, atomContext = atomContext)
    }
}
