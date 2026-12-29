package me.noynto.eosa.checkout;

/**
 * Le transfert a été refusé et n'a pas eu lieu, à coup sûr. Toute autre erreur laisse le doute : le transfert a pu
 * être fait.
 */
public class TransferRefusedException extends RuntimeException {

    public TransferRefusedException(String message, Throwable cause) {
        super(message, cause);
    }

}
