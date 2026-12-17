package org.badlion.titans;
import java.time.Duration;
import java.util.UUID;
public final class ProofLockProbe {
    public static void main(String[] args)throws Exception{
        SessionJoinCoordinator.Guard guard;
        try{guard=SessionJoinCoordinator.acquire(UUID.fromString(args[0]),Duration.ofMillis(Long.parseLong(args[1])));}
        catch(java.io.IOException busy){System.out.println("busy");System.exit(2);return;}
        try(guard){System.out.println("acquired");System.out.flush();Thread.sleep(Long.parseLong(args[2]));}
    }
}
