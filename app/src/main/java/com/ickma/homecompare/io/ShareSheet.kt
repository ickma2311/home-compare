package com.ickma.homecompare.io

import android.content.Context
import com.ickma.homecompare.data.AppData
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.ShareText

object ShareSheet {
    fun shareHome(context: Context, home: Home, data: AppData) =
        ExternalActions.share(context, home.title, ShareText.home(home, data))

    fun shareAll(context: Context, homes: List<Home>, data: AppData) =
        ExternalActions.share(context, "Home Compare", ShareText.all(homes, data))
}
