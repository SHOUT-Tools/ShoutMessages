# Shout Messages

Thanks for trying out Shout Messages, an app that sends text and data messages when the Web is unavailable. Here is some helpful information to get you started.


## Installing Shout

To work properly when installed directly from APK, the app needs to grant the user the Default SMS Messenger role. In recent versions of Android this has become more difficult to grant. So newer phones will need extra security steps to allow this. On a newer Samsung Galaxy phone, for example, you will need to go into Settings and choose “allow restricted settings” before the app will let you choose default status.


## The Handshake

After an initial invitation, the parties exchange public keys over SMS. At the end there is an out-of-bound verification step to make sure there has been no attacker in the middle. 

Along the way there is an internal check to make sure that the public key promises what the inviter has promised. And each public key arrives with a session nonce.


## How Shout Works

Shout turns SMS into a channel for encrypted payloads of text and images (and any other file types we might support in the future.) For a short chat message, this only requires one or two SMS messages. For small image files, it might take a sequence of between 12 and 40 messages.

At the other end, after receiving the last chunk of the series, the phone reassembles the segments back into a single blob of data. This blob payload is a package offering the recipient both encrypted data and one of the keys needed by the system that encrypted it, to keep the Signal-style double ratchet advancing to the next step. (That key is why even a short chat message takes up a few more characters.)

Before the app can decrypt, it needs to inspect each arriving segment, which comes with metadata letting us know what order to reassemble things and what chunk belongs with which message. This information is provided by a prefix offering a few different bytes:

* A Shout message signature
* A byte with bits that tell us whether we have reached the end of the chunks or should wait for more
* Buffer ID (what message does this part belong to?)
* Index ID (what number is this part in the sequence?)

That is then followed by the payload. The payload is decrypted and inserted into a DB. 

When the sequence of chunks is determined to be complete, the individual payloads are reassembled into one single complete payload. We then decrypt this using our double ratchet (below) and it shows up in the chat as a message.


## The Encryption

Each encrypted payload comes with its own metadata prefix that is available after decryption. This metadata provides information on what type of data this is and what the length is.

Messages are encrypted using an implementation of double ratcheting for SMS. 

