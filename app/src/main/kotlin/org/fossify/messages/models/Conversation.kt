package org.fossify.messages.models

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.fossify.messages.R
import org.fossify.messages.extensions.deleteConversation
import org.fossify.messages.extensions.deleteStandardConversation


@Entity(tableName = "conversations", indices = [(Index(value = ["thread_id"], unique = true))])
data class Conversation(
    @PrimaryKey @ColumnInfo(name = "thread_id") var threadId: Long,
    @ColumnInfo(name = "snippet") var snippet: String,
    @ColumnInfo(name = "date") var date: Int,
    @ColumnInfo(name = "read") var isRead: Boolean,
    @ColumnInfo(name = "title") var title: String,
    @ColumnInfo(name = "contact_name") var contactName: String = "",
    @ColumnInfo(name = "photo_uri") var photoUri: String,
    @ColumnInfo(name = "is_group_conversation") var isGroupConversation: Boolean,
    @ColumnInfo(name = "phone_number") var phoneNumber: String,
    @ColumnInfo(name = "is_scheduled") var isScheduled: Boolean = false,
    @ColumnInfo(name = "uses_custom_title") var usesCustomTitle: Boolean = false,
    @ColumnInfo("thumbnails_visible") var isShowingThumbnails: Boolean = true,
    @ColumnInfo(name = "archived") var isArchived: Boolean = false,
    var isSecureInstance: Boolean = false,
    var isParentOfSecureInstance: Boolean = false,
    var isHidden: Boolean = false,
    var unreadCount: Int = 0

) {

    companion object {
        fun areItemsTheSame(old: Conversation, new: Conversation): Boolean {
            return old.threadId == new.threadId
        }

        fun areContentsTheSame(old: Conversation, new: Conversation): Boolean {
            return old.snippet == new.snippet &&
                old.date == new.date &&
                old.isRead == new.isRead &&
                old.title == new.title &&
                old.contactName == new.contactName &&
                old.photoUri == new.photoUri &&
                old.isGroupConversation == new.isGroupConversation &&
                old.phoneNumber == new.phoneNumber
        }

        class DeleteDialogLogic {
            enum class DialogType {
                STANDARD_SMS_WITH_NO_SECURE_CHAT,
                STANDARD_SMS_PARENT_OF_SECURE_CHAT,
                SECURE_CHAT
            }

            fun getType(conversation: Conversation): DeleteDialogLogic.DialogType {
                var type = DialogType.STANDARD_SMS_WITH_NO_SECURE_CHAT

                if (conversation.isSecureInstance) {
                    type = DialogType.SECURE_CHAT
                }
                if (conversation.isParentOfSecureInstance) {
                    type = DialogType.STANDARD_SMS_PARENT_OF_SECURE_CHAT
                }
                return type
            }

            fun getHeadline(type: DialogType, context: Context): String {
                return context.getString(
                    when(type) {
                        DialogType.STANDARD_SMS_WITH_NO_SECURE_CHAT -> R.string.delete_headline_chat
                        DialogType.STANDARD_SMS_PARENT_OF_SECURE_CHAT -> R.string.delete_headline_parent
                        DialogType.SECURE_CHAT -> R.string.delete_headline_secure
                    }
                )
            }

            fun getBlurb(type: DialogType, context: Context): String {
                return context.getString(
                    when(type) {
                        DialogType.STANDARD_SMS_WITH_NO_SECURE_CHAT -> R.string.delete_blurb_chat
                        DialogType.STANDARD_SMS_PARENT_OF_SECURE_CHAT -> R.string.delete_blurb_you_have_both_chats_so_which_one_or_both
                        DialogType.SECURE_CHAT -> R.string.delete_blurb_chat
                    }
                )
            }

            fun getPrimaryButtonLabel(type: DialogType, context: Context): String {
                return context.getString(
                    when(type) {
                        DialogType.STANDARD_SMS_PARENT_OF_SECURE_CHAT -> R.string.delete_blurb_button_label_delete_this_chat_only
                        else -> R.string.delete
                    }
                )
            }

            fun getSecondaryButtonLabel(type: DialogType, context: Context): String {
                return context.getString(R.string.delete_blurb_button_label_delete_both)
            }

            fun getSecondaryButtonIsVisible(type: DialogType): Boolean {
                return when(type) {
                    DialogType.SECURE_CHAT -> true
                    else -> false
                }
            }

        }

    }
}
