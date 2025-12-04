import subprocess
import random

print("Shout CLI")

sender = "+18056440275"

buffer_id = random.randint(0, 254)
buffer_id_encoded = f"{buffer_id:02X}"

message_index = 0
message_index_encoded = f"{message_index:03X}"

print(f"Sending Shout message {buffer_id_encoded}, index {message_index_encoded}")


hello_world_message = f']{buffer_id_encoded}{message_index}VONOlGeoKAm9XWuuMMfkF/Xm/TcOAKuz48JXkHKnnKJPH/E8pfDzLvM='

subprocess.run(["adb","emu","sms","send", sender, hello_world_message])




# TODO: Expand into multipurpose command line utility that will do things like:
#
# - Accept messages and image attachments from server
# - Set different senders
# - Set different messages
# - Encrypt, annotate and send plaintext messages
