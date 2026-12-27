package com.manyi.lianzhouftp.ui

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatImageView
import androidx.recyclerview.widget.RecyclerView
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.FileKind
import com.manyi.lianzhouftp.data.model.RemoteEntry
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.rippleBg
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.ui.widget.FileTypeIconView
import com.manyi.lianzhouftp.util.Formatters

class FileListAdapter(
    private val context: android.content.Context,
    private val isSelected: (RemoteEntry) -> Boolean,
    private val onClick: (RemoteEntry) -> Unit,
    private val onLongClick: (RemoteEntry) -> Unit,
    private val onMore: (RemoteEntry) -> Unit,
) : RecyclerView.Adapter<FileListAdapter.VH>() {
    private val items = ArrayList<RemoteEntry>()
    var selectionMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    fun submitList(list: List<RemoteEntry>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH = VH(buildRow())

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class VH(root: View) : RecyclerView.ViewHolder(root) {
        private val row: LinearLayout = (root as LinearLayout).getChildAt(0) as LinearLayout
        private val icon: FileTypeIconView = (row.getChildAt(0) as FrameLayout).getChildAt(0) as FileTypeIconView
        private val badgeBox: FrameLayout = row.getChildAt(0) as FrameLayout
        private val name: android.widget.TextView = ((row.getChildAt(1) as LinearLayout).getChildAt(0)) as android.widget.TextView
        private val meta: android.widget.TextView = ((row.getChildAt(1) as LinearLayout).getChildAt(1)) as android.widget.TextView
        private val indicator: AppCompatImageView = row.getChildAt(2) as AppCompatImageView
        private val more = row.getChildAt(3) as com.google.android.material.button.MaterialButton

        fun bind(entry: RemoteEntry) {
            name.text = entry.name
            icon.setKind(entry.kind)
            badgeBox.background = null
            val date = if (entry.modified > 0) Formatters.date(entry.modified) else context.getString(R.string.not_available)
            val size = if (entry.isDirectory) "文件夹" else Formatters.size(entry.size)
            meta.text = buildString {
                append(size)
                append(" · ")
                append(date)
                if (entry.isSymlink) append(" · 链接")
            }
            if (entry.isDirectory) {
                name.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD))
            } else {
                name.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL))
            }
            val selected = isSelected(entry)
            row.background = if (selected) {
                context.roundedBg(context.color(R.color.weilian_primary_container), 13f)
            } else {
                context.rippleBg(android.graphics.Color.TRANSPARENT, 13f, if (context.isNightCompat()) 0x22FFFFFF else 0x12000000)
            }
            if (selectionMode) {
                indicator.visibility = View.VISIBLE
                more.visibility = View.GONE
                indicator.setImageResource(if (selected) R.drawable.ic_check else 0)
                indicator.background = if (selected) {
                    context.roundedBg(context.color(R.color.weilian_primary), 11f)
                } else {
                    context.roundedBg(android.graphics.Color.TRANSPARENT, 11f, context.color(R.color.weilian_outline_variant), 1)
                }
                indicator.imageTintList = context.colorState(R.color.weilian_on_primary)
            } else {
                indicator.visibility = View.VISIBLE
                indicator.background = null
                indicator.setImageResource(R.drawable.ic_chevron_right)
                indicator.imageTintList = context.colorState(R.color.weilian_icon_muted)
                more.visibility = View.VISIBLE
            }
            row.setOnClickListener { onClick(entry) }
            row.setOnLongClickListener {
                onLongClick(entry)
                true
            }
            more.setOnClickListener { onMore(entry) }
        }
    }

    private fun buildRow(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(context.dp(8), 0, context.dp(8), 0)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(6), context.dp(9), context.dp(4), context.dp(9))
            minimumHeight = context.dp(62)
            isClickable = true
            isLongClickable = true
        }
        val badgeBox = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(context.dp(40), context.dp(40))
        }
        val icon = FileTypeIconView(context, FileKind.OTHER)
        badgeBox.addView(icon, FrameLayout.LayoutParams(context.dp(40), context.dp(40)))
        row.addView(badgeBox)
        val textBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(11), 0, context.dp(4), 0)
        }
        val title = context.textView("", 14.5f, R.color.weilian_on_surface).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val meta = context.textView("", 10.8f, R.color.weilian_on_surface_variant).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, context.dp(4), 0, 0)
        }
        textBox.addView(title)
        textBox.addView(meta)
        row.addView(textBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val indicator = AppCompatImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(context.dp(22), context.dp(22))
            scaleType = android.widget.ImageView.ScaleType.CENTER
            setPadding(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
        }
        row.addView(indicator)
        val more = context.iconButton(R.drawable.ic_more, R.color.weilian_on_surface_variant, background = false)
        more.layoutParams = LinearLayout.LayoutParams(context.dp(38), context.dp(38))
        row.addView(more)
        root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(View(context).apply {
            setBackgroundColor(context.color(R.color.weilian_outline))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(1)).apply {
                marginStart = context.dp(58)
            }
        })
        return root
    }

    private fun textView(context: android.content.Context, value: String, size: Float, colorId: Int, bold: Boolean): android.widget.TextView =
        context.textView(value, size, colorId, bold)

    private fun android.content.Context.isNightCompat(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
}
