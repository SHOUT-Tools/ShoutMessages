import subprocess

print("Shout CLI")

sender = "+18056440275"
hello_world_message = "]2D000VONOlGeoKAm9XWuuMMfkF/Xm/TcOAKuz48JXkHKnnKJPH/E8pfDzLvM="


subprocess.run(["adb","emu","sms","send", sender, hello_world_message])




# TODO: Expand into multipurpose command line utility that will do things like:
#
# - Accept messages and image attachments from server
# - Set different senders
# - Set different messages
# - Encrypt, annotate and send plaintext messages
