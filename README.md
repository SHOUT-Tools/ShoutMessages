# ShoutSMS

Thanks for trying out ShoutSMS, an app that sends text and data messages when the Web is unavailable. Here is some helpful information to get you started.


## Installing Shout

To work properly when installed directly from APK, the app needs to grant the user the Default SMS Messenger role. In recent versions of Android this has become more difficult to grant. So newer phones will need extra security steps to allow this. On a newer Samsung Galaxy phone, for example, you will need to go into Settings and choose “allow restricted settings” before the app will let you choose default status.


## The Handshake

After an initial invitation, the parties exchange public keys over SMS. At the end there is an out-of-bound verification step to make sure there has been no attacker in the middle. 

Along the way there is an internal check to make sure that the public key promises what the inviter has promised. And each public key arrives with a session nonce.


## The Transport Layer 

Shout delivers encrypted payloads of text and images (and will eventually be able to send any file attachment). Although a text message may only require just one encrypted SMS message, images and other attachments are chunked into multiple SMS messages. At the other end these message parts are reassembled into a single sequence before decryption happens.

Each chunk of encrypted data is prepended by Shout transport protocol information. These bytes are roughly in this format:

Continuing or terminating: One character indicating whether this is the last chunk in the sequence, completing the original message, or whether the receiver should expect more chunks to arrive soon.
Buffer ID: A hex number identifying what the original message is that this chunk belongs to
Index ID: A hex number indicating what index this chunk is in the sequence.

That is then followed by the payload. The payload is decrypted and inserted into a DB. 

When the sequence of chunks is determined to be complete, the individual payloads are reassembled into one single complete payload. We then decrypt this using our double ratchet (below) and it shows up in the chat as a message.


## The Encryption

Each encrypted payload comes with its own metadata prefix that is available after decryption. This metadata provides information on what type of data this is and what the length is.

Messages are encrypted using an implementation of double ratcheting for SMS. 

