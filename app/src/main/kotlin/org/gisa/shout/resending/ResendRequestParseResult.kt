package org.gisa.shout.resending


class ResendRequestParseResult(var bufferId: Int, var partIds: ArrayList<Int>) {
    fun validResendRequest(): Boolean {
        return this.bufferId > -1
    }
}
