package org.fossify.messages.adapters

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.provider.Telephony
import android.util.Log
import android.util.Size
import android.util.TypedValue
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.appcompat.content.res.AppCompatResources
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.SimpleItemAnimator
import androidx.viewbinding.ViewBinding
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.FitCenter
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.Target
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.adapters.MyRecyclerViewListAdapter
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.extensions.*
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.views.MyRecyclerView
import org.fossify.messages.R
import org.fossify.messages.activities.NewConversationActivity
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.activities.VCardViewerActivity
import org.fossify.messages.databinding.*
import org.fossify.messages.dialogs.DeleteConfirmationDialog
import org.fossify.messages.dialogs.MessageDetailsDialog
import org.fossify.messages.dialogs.SelectTextDialog
import org.fossify.messages.extensions.*
import org.fossify.messages.helpers.*
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.Message
import org.fossify.messages.models.ThreadItem
import org.fossify.messages.models.ThreadItem.*
import org.fossify.messages.adapters.ThreadItemDiffCallback.Payload
import tools.shout.mobile.models.SecureAttachment
import tools.shout.mobile.utils.contacts.ShoutContactsHelper
import android.text.format.Formatter.formatShortFileSize

class ThreadAdapter(
    activity: SimpleActivity,
    recyclerView: MyRecyclerView,
    itemClick: (Any) -> Unit,
    val shouldShowSecureMessages: Boolean,
    val isRecycleBin: Boolean,
    val isSecure: Boolean,
    val fetchEncryptedAttachment: (Long) -> SecureAttachment?,
    val launchSecureImageActivity: (Long) -> Unit,
    val deleteMessages: (messages: List<Message>, toRecycleBin: Boolean, fromRecycleBin: Boolean) -> Unit,
    val cancelSendingJob: (Long) -> Unit,
    val cancelIncomingImage: (Int) -> Unit,
    val mainChatPartnerName: String? = null,
    val mainChatPartnerPhotoUri: String? = null,
    val isShowingThumbnails: () -> Boolean = { true }
    ) : MyRecyclerViewListAdapter<ThreadItem>(activity, recyclerView, ThreadItemDiffCallback(), itemClick) {
    private var fontSize = activity.getTextSize()

    @SuppressLint("MissingPermission")
    private val hasMultipleSIMCards = (activity.subscriptionManagerCompat().activeSubscriptionInfoList?.size ?: 0) > 1
    private val maxChatBubbleWidth = activity.usableScreenSize.x * 0.8f

    init {
        setupDragListener(true)
        setHasStableIds(true)
        (recyclerView.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
    }

    override fun getActionMenuId() = R.menu.cab_thread

    override fun prepareActionMode(menu: Menu) {
        val isOneItemSelected = isOneItemSelected()
        val selectedItem = getSelectedItems().firstOrNull() as? Message
        val hasText = selectedItem?.body != null && selectedItem.body != ""
        menu.apply {
            findItem(R.id.cab_copy_to_clipboard).isVisible = isOneItemSelected && hasText
            findItem(R.id.cab_save_as).isVisible = isOneItemSelected && selectedItem?.attachment?.attachments?.size == 1
            findItem(R.id.cab_share).isVisible = isOneItemSelected && hasText
            findItem(R.id.cab_forward_message).isVisible = isOneItemSelected
            findItem(R.id.cab_select_text).isVisible = isOneItemSelected && hasText
            findItem(R.id.cab_properties).isVisible = isOneItemSelected
            findItem(R.id.cab_restore).isVisible = isRecycleBin
        }
    }

    override fun actionItemPressed(id: Int) {
        if (selectedKeys.isEmpty()) {
            return
        }

        when (id) {
            R.id.cab_copy_to_clipboard -> copyToClipboard()
            R.id.cab_save_as -> saveAs()
            R.id.cab_share -> shareText()
            R.id.cab_forward_message -> forwardMessage()
            R.id.cab_select_text -> selectText()
            R.id.cab_delete -> askConfirmDelete()
            R.id.cab_restore -> askConfirmRestore()
            R.id.cab_select_all -> selectAll()
            R.id.cab_properties -> showMessageDetails()
        }
    }

    override fun getSelectableItemCount() = currentList.filterIsInstance<Message>().size

    override fun getIsItemSelectable(position: Int) = !isThreadDateTime(position)

    override fun getItemSelectionKey(position: Int) = (currentList.getOrNull(position) as? Message)?.hashCode()

    override fun getItemKeyPosition(key: Int) = currentList.indexOfFirst { (it as? Message)?.hashCode() == key }

    override fun onActionModeCreated() {}

    override fun onActionModeDestroyed() {}

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = when (viewType) {
            THREAD_LOADING -> ItemThreadLoadingBinding.inflate(layoutInflater, parent, false)
            THREAD_DATE_TIME -> ItemThreadDateTimeBinding.inflate(layoutInflater, parent, false)
            THREAD_SENT_MESSAGE_ERROR -> ItemThreadErrorBinding.inflate(layoutInflater, parent, false)
            THREAD_SENT_MESSAGE_SENT -> ItemThreadSuccessBinding.inflate(layoutInflater, parent, false)
            THREAD_SENT_MESSAGE_SENDING -> ItemThreadSendingBinding.inflate(layoutInflater, parent, false)
            THREAD_INCOMING_SEQUENCE -> ItemThreadIncomingBinding.inflate(layoutInflater, parent, false)
            THREAD_OUTGOING_SEQUENCE -> ItemThreadOutgoingBinding.inflate(layoutInflater, parent, false)
            THREAD_SECURE_HEADER -> ItemSecureHeaderBinding.inflate(layoutInflater, parent, false)
            THREAD_INSECURE_HEADER -> ItemInsecureHeaderBinding.inflate(layoutInflater, parent, false)
            else -> ItemMessageBinding.inflate(layoutInflater, parent, false)
        }

        return ThreadViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        onBindViewHolder(holder, position, mutableListOf())
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty()) {
            val item = getItem(position)
            for (payload in payloads) {
                when (payload) {
                    is Payload.IncomingProgressChanged -> {
                        if (item is ThreadIncomingProgress) {
                            val binding = ItemThreadIncomingBinding.bind(holder.itemView)
                            binding.labelPartsReceived.text = "${payload.numPartsReceived} parts of several"
                            binding.labelReceivingImage.text = if (payload.isFinalizing) {
                                "Finalizing the image..."
                            } else {
                                "Receiving image..."
                            }
                        }
                    }
                    is Payload.OutgoingProgressChanged -> {
                        if (item is ThreadOutgoingProgress) {
                            val binding = ItemThreadOutgoingBinding.bind(holder.itemView)
                            binding.tvImageSendingStatus.text = "${payload.numPartsSent} parts of ${item.numPartsTotal}"
                            if (item.numPartsTotal > 0) {
                                val progress = (payload.numPartsSent.toFloat() / item.numPartsTotal.toFloat() * 100).toInt()
                                binding.progressWheel.setProgress(progress, true)
                            }

                            if (item.isCanceled) {
                                binding.tvImageSendingStatus.text = "Canceled"
                                binding.outgoingImageLayout.setBackgroundColor(resources.getColor(R.color.ok_thanks_gray))
                            }
                        }
                    }
                }
            }
        }
        else {
            val item = getItem(position)
            val isClickable = item is ThreadError || item is Message
            val isLongClickable = item is Message
            holder.bindView(item, isClickable, isLongClickable) { itemView, _ ->
                when (item) {
                    is ThreadLoading -> setupThreadLoading(itemView)
                    is ThreadDateTime -> setupDateTime(itemView, item)
                    is ThreadError -> setupThreadError(itemView)
                    is ThreadSent -> setupThreadSuccess(itemView, item.delivered)
                    is ThreadSending -> setupThreadSending(itemView)
                    is ThreadIncomingProgress -> setupThreadIncomingProgress(
                        itemView,
                        item.numPartsReceived,
                        item.id,
                        item.isFinalizing
                    )
                    is ThreadOutgoingProgress -> setupThreadOutgoingProgress(itemView, item.numPartsSent, item.numPartsTotal, item.isCanceled, item.id.toLong())
                    is Message -> setupView(holder, itemView, item, isSecure)
                    is ThreadSecureHeader -> return@bindView
                    is ThreadInsecureHeader -> return@bindView
                }
            }
            bindViewHolder(holder)
        }
    }

    override fun getItemId(position: Int): Long {
        return when (val item = getItem(position)) {
            is Message -> Message.getStableId(item)
            is ThreadIncomingProgress -> Long.MIN_VALUE + item.id
            is ThreadOutgoingProgress -> Long.MIN_VALUE / 2 + item.id
            else -> item.hashCode().toLong()
        }
    }

    override fun getItemViewType(position: Int): Int {
        return when (val item = getItem(position)) {
            is ThreadLoading -> THREAD_LOADING
            is ThreadDateTime -> THREAD_DATE_TIME
            is ThreadError -> THREAD_SENT_MESSAGE_ERROR
            is ThreadSent -> THREAD_SENT_MESSAGE_SENT
            is ThreadSending -> THREAD_SENT_MESSAGE_SENDING
            is ThreadIncomingProgress -> THREAD_INCOMING_SEQUENCE
            is ThreadOutgoingProgress -> THREAD_OUTGOING_SEQUENCE
            is ThreadSecureHeader -> THREAD_SECURE_HEADER
            is ThreadInsecureHeader -> THREAD_INSECURE_HEADER
            is Message -> if (item.isReceivedMessage()) THREAD_RECEIVED_MESSAGE else THREAD_SENT_MESSAGE
        }
    }

    private fun copyToClipboard() {
        val firstItem = getSelectedItems().firstOrNull() as? Message ?: return
        activity.copyToClipboard(firstItem.body)
    }

    private fun saveAs() {
        val firstItem = getSelectedItems().firstOrNull() as? Message ?: return
        val attachment = firstItem.attachment?.attachments?.first() ?: return
        (activity as ThreadActivity).saveMMS(attachment.mimetype, attachment.uriString)
    }

    private fun shareText() {
        val firstItem = getSelectedItems().firstOrNull() as? Message ?: return
        activity.shareTextIntent(firstItem.body)
    }

    private fun selectText() {
        val firstItem = getSelectedItems().firstOrNull() as? Message ?: return
        if (firstItem.body.trim().isNotEmpty()) {
            SelectTextDialog(activity, firstItem.body)
        }
    }

    private fun showMessageDetails() {
        val message = getSelectedItems().firstOrNull() as? Message ?: return
        MessageDetailsDialog(activity, message)
    }

    private fun askConfirmDelete() {
        val itemsCnt = selectedKeys.size

        // not sure how we can get UnknownFormatConversionException here, so show the error and hope that someone reports it
        val items = try {
            resources.getQuantityString(R.plurals.delete_messages, itemsCnt, itemsCnt)
        } catch (e: Exception) {
            activity.showErrorToast(e)
            return
        }

        val baseString = if (activity.config.useRecycleBin && !isRecycleBin) {
            org.fossify.commons.R.string.move_to_recycle_bin_confirmation
        } else {
            org.fossify.commons.R.string.deletion_confirmation
        }
        val question = String.format(resources.getString(baseString), items)

        DeleteConfirmationDialog(activity, question, activity.config.useRecycleBin && !isRecycleBin) { skipRecycleBin ->
            ensureBackgroundThread {
                val messagesToRemove = getSelectedItems()
                if (messagesToRemove.isNotEmpty()) {
                    val toRecycleBin = !skipRecycleBin && activity.config.useRecycleBin && !isRecycleBin
                    deleteMessages(messagesToRemove.filterIsInstance<Message>(), toRecycleBin, false)
                }
            }
        }
    }

    private fun askConfirmRestore() {
        val itemsCnt = selectedKeys.size

        // not sure how we can get UnknownFormatConversionException here, so show the error and hope that someone reports it
        val items = try {
            resources.getQuantityString(R.plurals.delete_messages, itemsCnt, itemsCnt)
        } catch (e: Exception) {
            activity.showErrorToast(e)
            return
        }

        val baseString = R.string.restore_confirmation
        val question = String.format(resources.getString(baseString), items)

        ConfirmationDialog(activity, question) {
            ensureBackgroundThread {
                val messagesToRestore = getSelectedItems()
                if (messagesToRestore.isNotEmpty()) {
                    deleteMessages(messagesToRestore.filterIsInstance<Message>(), false, true)
                }
            }
        }
    }

    private fun forwardMessage() {
        val message = getSelectedItems().firstOrNull() as? Message ?: return
        val attachment = message.attachment?.attachments?.firstOrNull()
        Intent(activity, NewConversationActivity::class.java).apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, message.body)

            if (attachment != null) {
                putExtra(Intent.EXTRA_STREAM, attachment.getUri())
            }

            activity.startActivity(this)
        }
    }

    private fun getSelectedItems() = currentList.filter { selectedKeys.contains((it as? Message)?.hashCode() ?: 0) } as ArrayList<ThreadItem>

    private fun isThreadDateTime(position: Int) = currentList.getOrNull(position) is ThreadDateTime

    fun updateMessages(newMessages: ArrayList<ThreadItem>, scrollPosition: Int = -1) {
        val latestMessages = newMessages.toMutableList()
        submitList(latestMessages) {
            if (scrollPosition != -1) {
                recyclerView.scrollToPosition(scrollPosition)
            }
        }
    }

    private fun setupView(holder: ViewHolder, view: View, message: Message, isSecure: Boolean) {
        ItemMessageBinding.bind(view).apply {
            threadMessageHolder.isSelected = selectedKeys.contains(message.hashCode())
            threadMessageBody.apply {
                text = message.body
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
                beVisibleIf(message.body.isNotEmpty())
                setOnLongClickListener {
                    holder.viewLongClicked()
                    true
                }

                setOnClickListener {
                    holder.viewClicked(message)
                }
            }

            if (message.isReceivedMessage()) {
                setupReceivedMessageView(messageBinding = this, message = message)
            } else {
                setupSentMessageView(messageBinding = this, message = message, isSecure)
            }

            // If there's an attachment, we add a child view to the message

            if (message.attachment?.attachments?.isNotEmpty() == true) {
                threadMessageAttachmentsHolder.beVisible()
                threadMessageAttachmentsHolder.removeAllViews()
                for (attachment in message.attachment.attachments) {
                    val mimetype = attachment.mimetype
                    when {
                        mimetype.isImageMimeType() || mimetype.isVideoMimeType() -> {
                            setupImageView(holder, binding = this, message, attachment)
                        }
                        mimetype.isVCardMimeType() -> setupVCardView(holder, threadMessageAttachmentsHolder, message, attachment)
                        else -> setupFileView(holder, threadMessageAttachmentsHolder, message, attachment)
                    }

                    threadMessagePlayOutline.beVisibleIf(mimetype.startsWith("video/"))
                }
            } else {
                threadMessageAttachmentsHolder.beGone()
                threadMessagePlayOutline.beGone()
            }
        }
    }

    private fun setupReceivedMessageView(messageBinding: ItemMessageBinding, message: Message) {
        messageBinding.apply {
            with(ConstraintSet()) {
                clone(threadMessageHolder)
                clear(threadMessageWrapper.id, ConstraintSet.END)
                connect(threadMessageWrapper.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
                applyTo(threadMessageHolder)
            }

            threadMessageSenderPhoto.beVisible()
            threadMessageSenderPhoto.setOnClickListener {
                val contact = message.getSender()!!
                activity.getContactFromAddress(contact.phoneNumbers.first().normalizedNumber) {
                    if (it != null) {
                        activity.startContactDetailsIntent(it)
                    }
                }
            }

            threadMessageBody.apply {
                background = AppCompatResources.getDrawable(activity, R.drawable.item_received_background)
                setTextColor(textColor)
                setLinkTextColor(activity.getProperPrimaryColor())
            }

            if (!activity.isFinishing && !activity.isDestroyed) {
                ShoutContactsHelper.loadContactImage(
                    activity,
                    path = message.senderPhotoUri,
                    imageView = threadMessageSenderPhoto,
                    placeholderName = mainChatPartnerName ?: message.senderName
                )
            }
        }
    }

    private fun setupSentMessageView(messageBinding: ItemMessageBinding, message: Message, isSecure: Boolean) {
        messageBinding.apply {
            with(ConstraintSet()) {
                clone(threadMessageHolder)
                clear(threadMessageWrapper.id, ConstraintSet.START)
                connect(threadMessageWrapper.id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
                applyTo(threadMessageHolder)
            }

            val primaryColor = if (isSecure) {
                activity.resources.getColor(R.color.ok_thanks_primary, activity.theme)
            }
            else {
                activity.resources.getColor(R.color.ok_thanks_accent, activity.theme)
            }

            val textColor = if (isSecure) {
                activity.resources.getColor(R.color.text_color_white, activity.theme)
            }
            else {
                activity.resources.getColor(R.color.text_color_black, activity.theme)
            }

            threadMessageBody.apply {
                updateLayoutParams<RelativeLayout.LayoutParams> {
                    removeRule(RelativeLayout.END_OF)
                    addRule(RelativeLayout.ALIGN_PARENT_END)
                }

                background = AppCompatResources.getDrawable(activity, R.drawable.item_sent_background)
                background.applyColorFilter(primaryColor)

                setTextColor(textColor)
                setLinkTextColor(contrastColor)

                if (message.isScheduled) {
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
                    val scheduledDrawable = AppCompatResources.getDrawable(activity, org.fossify.commons.R.drawable.ic_clock_vector)?.apply {
                        applyColorFilter(contrastColor)
                        val size = lineHeight
                        setBounds(0, 0, size, size)
                    }

                    setCompoundDrawables(null, null, scheduledDrawable, null)
                } else {
                    typeface = Typeface.DEFAULT
                    setCompoundDrawables(null, null, null, null)
                }
            }
        }
    }

    private fun setupImageView(holder: ViewHolder, binding: ItemMessageBinding, message: Message, attachment: Attachment) {
        if (shouldShowSecureMessages) {
            setupSecureImageView(holder, binding, message, attachment)
        } else {
            setupNormalImageView(holder, binding, message, attachment)
        }
    }

    private fun setupNormalImageView(holder: ViewHolder, binding: ItemMessageBinding, message: Message, attachment: Attachment) = binding.apply {
        val mimetype = attachment.mimetype
        val uri = attachment.getUri()
        val imageView = ItemAttachmentImageBinding.inflate(layoutInflater)
        threadMessageAttachmentsHolder.addView(imageView.root)

        val placeholderDrawable = ColorDrawable(Color.TRANSPARENT)
        val isTallImage = attachment.height > attachment.width
        val transformation = if (isTallImage) CenterCrop() else FitCenter()
        val options = RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
            .placeholder(placeholderDrawable)
            .transform(transformation)

        var builder = Glide.with(root.context)
                .load(uri)
                .apply(options)
                .listener(object : RequestListener<Drawable> {
                    override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>, isFirstResource: Boolean): Boolean {
                        e?.also {
                            for (t in e.getRootCauses()) {
                                Log.e("SHOUT", "Caused by", t)
                            }

                        }
                         threadMessagePlayOutline.beGone()
                         threadMessageAttachmentsHolder.removeView(imageView.root)
                        return false
                    }

                    override fun onResourceReady(dr: Drawable, a: Any, t: Target<Drawable>, d: DataSource, i: Boolean) = false
            })

            // limit attachment sizes to avoid causing OOM
            var wantedAttachmentSize = Size(attachment.width, attachment.height)
            if (wantedAttachmentSize.width > maxChatBubbleWidth) {
                val newHeight = wantedAttachmentSize.height / (wantedAttachmentSize.width / maxChatBubbleWidth)
                wantedAttachmentSize = Size(maxChatBubbleWidth.toInt(), newHeight.toInt())
            }

            builder = if (isTallImage) {
                builder.override(wantedAttachmentSize.width, wantedAttachmentSize.width)
            } else {
                builder.override(wantedAttachmentSize.width, wantedAttachmentSize.height)
            }

            try {
                builder.into(imageView.attachmentImage)
            } catch (ignore: Exception) {

            }

            imageView.attachmentImage.setOnClickListener {
                if (actModeCallback.isSelectable) {
                    holder.viewClicked(message)
                } else if (message.type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
                    holder.viewClicked(message)
                } else {
                    activity.launchViewIntent(uri, mimetype, attachment.filename)
                }
            }
            imageView.root.setOnLongClickListener {
                holder.viewLongClicked()
                true
            }
    }

    private fun setupSecureImageView(holder: ViewHolder, binding: ItemMessageBinding, message: Message, attachment: Attachment) = binding.apply {
        val secureImageView = ItemSecureImageBinding.inflate(layoutInflater)
        threadMessageAttachmentsHolder.addView(secureImageView.root)
        val shouldJustShowThumbnail = getShouldShowThumbnail(message)
        secureImageView.imagePreview.setImageResource(R.drawable.ic_image_vector)

        attachment.id?.also { id ->
            secureImageView.incomingLayout.setOnClickListener {
                launchSecureImageActivity(id)
            }

            CoroutineScope(Dispatchers.IO).launch {
                fetchEncryptedAttachment(id)?.also { encryptedAttachment ->

                    withContext(Dispatchers.Main) {
                        secureImageView.labelSize.text = formatShortFileSize(holder.itemView.context, encryptedAttachment.bytes.size.toLong())

                        if (!shouldJustShowThumbnail) {
                            val options = RequestOptions()
                                .override(150, 150)
                                .centerCrop()

                            val builder = Glide.with(root.context)
                                .asBitmap()
                                .load(encryptedAttachment.bytes)
                                .apply(options)

                            try {
                                builder.into(secureImageView.imagePreview)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
                    return@also
                }
            }
        }
    }

    private fun getShouldShowThumbnail(message: Message): Boolean {
        return !isShowingThumbnails()
    }

    private fun setupVCardView(holder: ViewHolder, parent: LinearLayout, message: Message, attachment: Attachment) {
        val uri = attachment.getUri()
        val vCardView = ItemAttachmentVcardBinding.inflate(layoutInflater).apply {
            setupVCardPreview(
                activity = activity,
                uri = uri,
                onClick = {
                    if (actModeCallback.isSelectable) {
                        holder.viewClicked(message)
                    } else {
                        val intent = Intent(activity, VCardViewerActivity::class.java).also {
                            it.putExtra(EXTRA_VCARD_URI, uri)
                        }
                        activity.startActivity(intent)
                    }
                },
                onLongClick = { holder.viewLongClicked() }
            )
        }.root

        parent.addView(vCardView)
    }

    private fun setupFileView(holder: ViewHolder, parent: LinearLayout, message: Message, attachment: Attachment) {
        val mimetype = attachment.mimetype
        val uri = attachment.getUri()
        val attachmentView = ItemAttachmentDocumentBinding.inflate(layoutInflater).apply {
            setupDocumentPreview(
                uri = uri,
                title = attachment.filename,
                mimeType = attachment.mimetype,
                onClick = {
                    if (actModeCallback.isSelectable) {
                        holder.viewClicked(message)
                    } else {
                        activity.launchViewIntent(uri, mimetype, attachment.filename)
                    }
                },
                onLongClick = { holder.viewLongClicked() }
            )
        }.root

        parent.addView(attachmentView)
    }

    private fun setupDateTime(view: View, dateTime: ThreadDateTime) {
        ItemThreadDateTimeBinding.bind(view).apply {
            threadDateTime.apply {
                text = (dateTime.date * 1000L).formatDateOrTime(
                    context = context,
                    hideTimeOnOtherDays = false,
                    showCurrentYear = false
                )
                setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
            }
            threadDateTime.setTextColor(textColor)

            threadSimIcon.beVisibleIf(hasMultipleSIMCards)
            threadSimNumber.beVisibleIf(hasMultipleSIMCards)
            if (hasMultipleSIMCards) {
                threadSimNumber.text = dateTime.simID
                threadSimNumber.setTextColor(textColor.getContrastColor())
                threadSimIcon.applyColorFilter(textColor)
            }
        }
    }

    private fun setupThreadSuccess(view: View, isDelivered: Boolean) {
        ItemThreadSuccessBinding.bind(view).apply {
            threadSuccess.setImageResource(if (isDelivered) R.drawable.ic_check_double_vector else org.fossify.commons.R.drawable.ic_check_vector)
            threadSuccess.applyColorFilter(textColor)
        }
    }

    private fun setupThreadError(view: View) {
        val binding = ItemThreadErrorBinding.bind(view)
        binding.threadError.setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize - 4)
    }

    private fun setupThreadSending(view: View) {
        ItemThreadSendingBinding.bind(view).threadSending.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
            setTextColor(textColor)
        }
    }

    private fun setupThreadIncomingProgress(view: View, numPartsReceived: Int?, id: Int, isFinalizing: Boolean) {
        ItemThreadIncomingBinding.bind(view).apply {
            numPartsReceived?.also {
                labelReceivingImage.text = if (isFinalizing) {
                    "Finalizing the image..."
                } else {
                    "Receiving image..."
                }
                labelPartsReceived.text = "$numPartsReceived parts of several"
            }
            buttonCancel.setOnClickListener {
                cancelIncomingImage(id)
            }

            ShoutContactsHelper.loadContactImage(
                view.context,
                path = mainChatPartnerPhotoUri ?: "",
                imageView = threadMessageSenderPhoto,
                placeholderName = mainChatPartnerName ?: ""
            )
            threadMessageSenderPhoto.beVisible()
        }
    }

    private fun setupThreadOutgoingProgress(view: View, messagesSent: Int, total: Int, isCanceled: Boolean, id: Long) {
        ItemThreadOutgoingBinding.bind(view).apply {
            progressWheel.show()
            if (total > 0) {
                val progress = (messagesSent.toFloat() / total.toFloat() * 100).toInt()
                progressWheel.setProgress(progress, true)
            }
            tvImageSendingLabel.text = "Sending..."
            tvImageSendingStatus.text = "$messagesSent parts of $total"
            buttonCancel.setOnClickListener {
                cancelSendingJob(id)
            }
            if (isCanceled) {
                outgoingImageLayout.setBackgroundColor(resources.getColor(R.color.ok_thanks_gray))
            }
        }
    }

    private fun setupThreadLoading(view: View) {
        val binding = ItemThreadLoadingBinding.bind(view)
        binding.threadLoading.setIndicatorColor(properPrimaryColor)
    }

    override fun onViewRecycled(holder: ViewHolder) {
        super.onViewRecycled(holder)
        if (!activity.isDestroyed && !activity.isFinishing) {
            val binding = (holder as ThreadViewHolder).binding
            if (binding is ItemMessageBinding) {
                Glide.with(activity).clear(binding.threadMessageSenderPhoto)
            } else if (binding is ItemThreadIncomingBinding) {
                Glide.with(activity).clear(binding.threadMessageSenderPhoto)
            }
        }
    }

    inner class ThreadViewHolder(val binding: ViewBinding) : ViewHolder(binding.root)
}

private class ThreadItemDiffCallback : DiffUtil.ItemCallback<ThreadItem>() {

    override fun areItemsTheSame(oldItem: ThreadItem, newItem: ThreadItem): Boolean {
        if (oldItem::class.java != newItem::class.java) return false
        return when (oldItem) {
            is ThreadLoading -> oldItem.id == (newItem as ThreadLoading).id
            is ThreadDateTime -> oldItem.date == (newItem as ThreadDateTime).date
            is ThreadError -> oldItem.messageId == (newItem as ThreadError).messageId
            is ThreadSent -> oldItem.messageId == (newItem as ThreadSent).messageId
            is ThreadSending -> oldItem.messageId == (newItem as ThreadSending).messageId
            is Message -> Message.areItemsTheSame(oldItem, newItem as Message)
            is ThreadIncomingProgress -> oldItem.id == (newItem as ThreadIncomingProgress).id
            is ThreadOutgoingProgress -> oldItem.id == (newItem as ThreadOutgoingProgress).id
            is ThreadSecureHeader -> oldItem.id == (newItem as ThreadSecureHeader).id
            is ThreadInsecureHeader -> oldItem.id == (newItem as ThreadInsecureHeader).id
        }
    }

    override fun areContentsTheSame(oldItem: ThreadItem, newItem: ThreadItem): Boolean {
        if (oldItem::class.java != newItem::class.java) return false
        return when (oldItem) {
            is ThreadLoading, is ThreadSending -> true
            is ThreadDateTime -> oldItem.simID == (newItem as ThreadDateTime).simID
            is ThreadError -> oldItem.messageText == (newItem as ThreadError).messageText
            is ThreadSent -> oldItem.delivered == (newItem as ThreadSent).delivered
            is Message -> Message.areContentsTheSame(oldItem, newItem as Message)
            is ThreadIncomingProgress -> {
                val newProgress = newItem as ThreadIncomingProgress
                oldItem.id == newProgress.id &&
                    oldItem.numPartsReceived == newProgress.numPartsReceived &&
                    oldItem.isFinalizing == newProgress.isFinalizing
            }
            is ThreadOutgoingProgress -> {
                val newProgress = newItem as ThreadOutgoingProgress
                oldItem.id == newProgress.id &&
                    oldItem.numPartsSent == newProgress.numPartsSent &&
                    oldItem.numPartsTotal == newProgress.numPartsTotal && oldItem.isCanceled == newProgress.isCanceled
            }
            is ThreadSecureHeader -> oldItem.id == (newItem as ThreadSecureHeader).id
            is ThreadInsecureHeader -> oldItem.id == (newItem as ThreadInsecureHeader).id
        }
    }

    override fun getChangePayload(oldItem: ThreadItem, newItem: ThreadItem): Any? {
        if (oldItem is ThreadIncomingProgress && newItem is ThreadIncomingProgress) {
            if (oldItem.numPartsReceived != newItem.numPartsReceived || oldItem.isFinalizing != newItem.isFinalizing) {
                return Payload.IncomingProgressChanged(newItem.numPartsReceived, newItem.isFinalizing)
            }
        }
        if (oldItem is ThreadOutgoingProgress && newItem is ThreadOutgoingProgress) {
            if (oldItem.numPartsSent != newItem.numPartsSent || oldItem.numPartsTotal != newItem.numPartsTotal || oldItem.isCanceled != newItem.isCanceled) {
                return Payload.OutgoingProgressChanged(newItem.numPartsSent, newItem.isCanceled)
            }
        }
        return super.getChangePayload(oldItem, newItem)
    }


    sealed class Payload {
        data class IncomingProgressChanged(val numPartsReceived: Int, val isFinalizing: Boolean): Payload()
        data class OutgoingProgressChanged(val numPartsSent: Int, val isCanceled: Boolean): Payload()
    }

}
