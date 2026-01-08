import subprocess
import random
import sys
import base64
import click
from Crypto import Random
from Crypto.Cipher import AES


print("Shout CLI")


def encrypt_message:
    # TODO look up the best way to do this so it matches our Android code. AES? Padding? Etc.
    # https://stackoverflow.com/questions/12524994/encrypt-and-decrypt-using-pycrypto-aes-256

# TODO: Accept command line arg for user_message.

sender = "+18056440275"

buffer_id = random.randint(0, 254)
buffer_id_encoded = f"{buffer_id:02X}"

message_index = 0
message_index_encoded = f"{message_index:03X}"

print(f"Sending Shout message {buffer_id_encoded}, index {message_index_encoded}")

user_message = sys.argv[0]

hello_world_preamble = f']02000'
hello_world_message = f']{buffer_id_encoded}{message_index}VONOlGeoKAm9XWuuMMfkF/Xm/TcOAKuz48JXkHKnnKJPH/E8pfDzLvM='

handshake_invite_message_alice = f''
handshake_acceptance_message_bob = f''

invite_text = "]00000IUhJuLvfn7p5Ur89zrOlKCiNWwaz5Rh8Q/DvUdLCclFkrO4="
acceptance_text = "]00000UUhBMCowBQYDK2VuAyEAxkwGo1m2o5Ljjag9JXbeo4mWiknXrptmDv6FgCJ1jg4yZTFiNTQyMC0wNWVkLTRmMWItOTVjMC0yODhhNGZjMDU5YjU="
reciprocation_text = "]00000LUhSMCowBQYDK2VuAyEAu3sDxFFPPBCwJLkFtLhbeQVDHDz5AuaN3Ee9AkL5NHM="

message_key_fixed = "ky3d2zK6DGomYLZHHWPfNkCaoka1bTYMVsUF6RgXa/g="



if user_message is None:
    outgoing_message = hello_world_message
else:
    outgoing_message = encrypt_message(user_message)


subprocess.run(["adb","emu","sms","send", sender, hello_world_message])

// adb emu sms send 5551212 <message>



# TODO: Expand into multipurpose command line utility that will do things like:
#
# - Longer term: Accept messages and image attachments from server
# - Longer term: Set different senders
