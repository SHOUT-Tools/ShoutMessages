import subprocess
import random

print("Shout CLI")

sender = "+18056440275"

buffer_id = random.randint(0, 254)
buffer_id_hex = hex(buffer_id)

print(f"Sending message from buffer ID {buffer_id_hex}")

hello_world_message = f'{buffer_id_hex}000VONOlGeoKAm9XWuuMMfkF/Xm/TcOAKuz48JXkHKnnKJPH/E8pfDzLvM='

subprocess.run(["adb","emu","sms","send", sender, hello_world_message])




# TODO: Expand into multipurpose command line utility that will do things like:
#
# - Accept messages and image attachments from server
# - Set different senders
# - Set different messages
# - Encrypt, annotate and send plaintext messages
